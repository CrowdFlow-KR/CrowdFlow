package ec.edu.uce.crowdflow.venue.domain.exception;

public class CapacityExceededException extends RuntimeException {

    public CapacityExceededException(int venueCapacity, int requestedTotal) {
        super("Zone capacities would add up to " + requestedTotal + ", above the venue capacity of " + venueCapacity);
    }
}
