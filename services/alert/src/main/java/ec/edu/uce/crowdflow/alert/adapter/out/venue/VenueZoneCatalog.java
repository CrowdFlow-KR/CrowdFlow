package ec.edu.uce.crowdflow.alert.adapter.out.venue;

import ec.edu.uce.crowdflow.alert.application.port.out.ZoneCatalog;
import ec.edu.uce.crowdflow.alert.domain.exception.NotFoundException;
import ec.edu.uce.crowdflow.alert.domain.exception.VenueUnavailableException;
import ec.edu.uce.crowdflow.alert.domain.model.ZoneCapacity;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Reads a zone from the venue service: GET /api/venues/{venueId}/zones/{zoneId}, with the caller's
 * token forwarded. Resilience (ADR-14): a 2 s timeout on the HTTP client, a retry for short glitches
 * and a circuit breaker that stops calling a venue service that keeps failing. While it is open, the
 * last known copy of the zone is used (zone capacities change rarely), so alerts keep flowing.
 */
public class VenueZoneCatalog implements ZoneCatalog {

    private static final Logger log = LoggerFactory.getLogger(VenueZoneCatalog.class);

    private final RestClient venue;
    private final CircuitBreaker circuitBreaker;
    private final Retry retry;
    private final Map<UUID, ZoneCapacity> lastKnown = new ConcurrentHashMap<>();

    public VenueZoneCatalog(RestClient venue, CircuitBreaker circuitBreaker, Retry retry) {
        this.venue = venue;
        this.circuitBreaker = circuitBreaker;
        this.retry = retry;
    }

    @Override
    public ZoneCapacity zone(UUID venueId, UUID zoneId) {
        String token = currentToken();
        Supplier<ZoneCapacity> call = () -> fetch(venueId, zoneId, token);
        Supplier<ZoneCapacity> guarded = CircuitBreaker.decorateSupplier(circuitBreaker, Retry.decorateSupplier(retry, call));
        try {
            ZoneCapacity zone = guarded.get();
            lastKnown.put(zoneId, zone);
            return zone;
        } catch (NotFoundException notFound) {
            throw notFound;
        } catch (RuntimeException failure) {
            ZoneCapacity cached = lastKnown.get(zoneId);
            if (cached != null && cached.venueId().equals(venueId)) {
                log.warn("venue service unavailable ({}), using the cached copy of zone {}", failure.getMessage(), zoneId);
                return cached;
            }
            throw new VenueUnavailableException("The venue service is unavailable and zone " + zoneId
                    + " is not cached", failure);
        }
    }

    private ZoneCapacity fetch(UUID venueId, UUID zoneId, String token) {
        try {
            ZoneResponse zone = venue.get()
                    .uri("/api/venues/{venueId}/zones/{zoneId}", venueId, zoneId)
                    .headers(headers -> {
                        if (token != null) {
                            headers.set(HttpHeaders.AUTHORIZATION, "Bearer " + token);
                        }
                    })
                    .retrieve()
                    .body(ZoneResponse.class);
            if (zone == null) {
                throw new IllegalStateException("Empty answer from the venue service");
            }
            return new ZoneCapacity(zone.venueId(), zone.id(), zone.name(), zone.capacity(), zone.alertOccupancy());
        } catch (HttpClientErrorException.NotFound notFound) {
            throw new NotFoundException("Zone " + zoneId + " of venue " + venueId + " not found");
        }
    }

    private static String currentToken() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication instanceof JwtAuthenticationToken jwt ? jwt.getToken().getTokenValue() : null;
    }

    /** The fields of the venue service's ZoneResponse that matter here. */
    record ZoneResponse(UUID id, UUID venueId, String name, int capacity, int alertOccupancy) {
    }
}
