package ec.edu.uce.crowdflow.notification.application.port.out;

import ec.edu.uce.crowdflow.notification.domain.model.Channel;
import java.util.List;
import java.util.UUID;

public interface ChannelStore {

    /** Channels of the venue plus the ones for every venue. */
    List<Channel> forVenue(UUID venueId);

    Channel save(Channel channel);

    boolean delete(UUID channelId);
}
