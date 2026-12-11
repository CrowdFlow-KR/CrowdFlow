package ec.edu.uce.crowdflow.notification.application.port.in;

import ec.edu.uce.crowdflow.notification.domain.model.Channel;
import ec.edu.uce.crowdflow.notification.domain.model.ChannelType;
import ec.edu.uce.crowdflow.notification.domain.model.Delivery;
import java.util.List;
import java.util.UUID;

public interface ChannelsUseCase {

    List<Channel> channels(UUID venueId);

    Channel addChannel(UUID venueId, ChannelType type, String target);

    void removeChannel(UUID channelId);

    List<Delivery> deliveries(UUID venueId);
}
