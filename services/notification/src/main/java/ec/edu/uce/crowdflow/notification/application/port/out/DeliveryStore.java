package ec.edu.uce.crowdflow.notification.application.port.out;

import ec.edu.uce.crowdflow.notification.domain.model.Delivery;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeliveryStore {

    Optional<Delivery> find(UUID alertId);

    Delivery save(Delivery delivery);

    List<Delivery> byVenue(UUID venueId);
}
