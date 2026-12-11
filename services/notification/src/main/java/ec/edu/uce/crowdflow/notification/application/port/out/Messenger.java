package ec.edu.uce.crowdflow.notification.application.port.out;

import ec.edu.uce.crowdflow.notification.domain.model.AlertNotice;
import ec.edu.uce.crowdflow.notification.domain.model.Channel;
import java.util.List;

/** Sends the message through the channels. Returns how many attempts it took; throws when it gave up. */
public interface Messenger {

    int send(AlertNotice notice, List<Channel> channels);
}
