package ec.edu.uce.crowdflow.alert.adapter.out.dynamodb;

import ec.edu.uce.crowdflow.alert.application.port.out.AlertStore;
import ec.edu.uce.crowdflow.alert.domain.model.Alert;
import ec.edu.uce.crowdflow.alert.domain.model.AlertStatus;
import ec.edu.uce.crowdflow.alert.domain.model.NotificationStatus;
import ec.edu.uce.crowdflow.alert.domain.model.Severity;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.GlobalSecondaryIndex;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.Projection;
import software.amazon.awssdk.services.dynamodb.model.ProjectionType;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.ResourceInUseException;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;

/** Alerts in DynamoDB, keyed by id, with a global secondary index by venue (the dashboard query). */
public class DynamoAlertStore implements AlertStore {

    static final String BY_VENUE = "byVenue";
    private static final Logger log = LoggerFactory.getLogger(DynamoAlertStore.class);

    private final DynamoDbClient dynamo;
    private final String table;

    public DynamoAlertStore(DynamoDbClient dynamo, String table) {
        this.dynamo = dynamo;
        this.table = table;
    }

    @Override
    public Alert save(Alert alert) {
        dynamo.putItem(request -> request.tableName(table).item(toItem(alert)));
        return alert;
    }

    @Override
    public Optional<Alert> find(UUID alertId) {
        var item = dynamo.getItem(r -> r.tableName(table).consistentRead(true)
                .key(Map.of("id", AttributeValue.fromS(alertId.toString())))).item();
        return item == null || item.isEmpty() ? Optional.empty() : Optional.of(fromItem(item));
    }

    @Override
    public List<Alert> findByVenue(UUID venueId) {
        QueryRequest request = QueryRequest.builder().tableName(table).indexName(BY_VENUE)
                .keyConditionExpression("venueId = :v")
                .expressionAttributeValues(Map.of(":v", AttributeValue.fromS(venueId.toString())))
                .build();
        return dynamo.queryPaginator(request).items().stream().map(DynamoAlertStore::fromItem).toList();
    }

    /** Local runs and tests only; Terraform creates the table in AWS with the same key and index. */
    public static void createTableIfMissing(DynamoDbClient dynamo, String table) {
        try {
            dynamo.createTable(r -> r.tableName(table).billingMode(BillingMode.PAY_PER_REQUEST)
                    .attributeDefinitions(attr("id"), attr("venueId"))
                    .keySchema(hash("id"))
                    .globalSecondaryIndexes(GlobalSecondaryIndex.builder().indexName(BY_VENUE)
                            .keySchema(hash("venueId"))
                            .projection(Projection.builder().projectionType(ProjectionType.ALL).build()).build()));
            dynamo.waiter().waitUntilTableExists(r -> r.tableName(table));
            log.info("Created DynamoDB table {}", table);
        } catch (ResourceInUseException alreadyThere) {
            log.debug("DynamoDB table {} already exists", table);
        }
    }

    static Map<String, AttributeValue> toItem(Alert alert) {
        Map<String, AttributeValue> item = new HashMap<>();
        item.put("id", AttributeValue.fromS(alert.id().toString()));
        item.put("venueId", AttributeValue.fromS(alert.venueId().toString()));
        item.put("zoneId", AttributeValue.fromS(alert.zoneId().toString()));
        item.put("zoneName", AttributeValue.fromS(alert.zoneName()));
        item.put("severity", AttributeValue.fromS(alert.severity().name()));
        item.put("occupancy", AttributeValue.fromN(Integer.toString(alert.occupancy())));
        item.put("capacity", AttributeValue.fromN(Integer.toString(alert.capacity())));
        item.put("status", AttributeValue.fromS(alert.status().name()));
        item.put("notificationStatus", AttributeValue.fromS(alert.notificationStatus().name()));
        item.put("openedAt", AttributeValue.fromS(alert.openedAt().toString()));
        if (alert.acknowledgedBy() != null) {
            item.put("acknowledgedBy", AttributeValue.fromS(alert.acknowledgedBy()));
            item.put("acknowledgedAt", AttributeValue.fromS(alert.acknowledgedAt().toString()));
        }
        if (alert.resolvedAt() != null) {
            item.put("resolvedAt", AttributeValue.fromS(alert.resolvedAt().toString()));
        }
        return item;
    }

    static Alert fromItem(Map<String, AttributeValue> item) {
        return new Alert(
                UUID.fromString(item.get("id").s()),
                UUID.fromString(item.get("venueId").s()),
                UUID.fromString(item.get("zoneId").s()),
                item.get("zoneName").s(),
                Severity.valueOf(item.get("severity").s()),
                Integer.parseInt(item.get("occupancy").n()),
                Integer.parseInt(item.get("capacity").n()),
                AlertStatus.valueOf(item.get("status").s()),
                NotificationStatus.valueOf(item.get("notificationStatus").s()),
                Instant.parse(item.get("openedAt").s()),
                item.containsKey("acknowledgedBy") ? item.get("acknowledgedBy").s() : null,
                item.containsKey("acknowledgedAt") ? Instant.parse(item.get("acknowledgedAt").s()) : null,
                item.containsKey("resolvedAt") ? Instant.parse(item.get("resolvedAt").s()) : null);
    }

    private static AttributeDefinition attr(String name) {
        return AttributeDefinition.builder().attributeName(name).attributeType(ScalarAttributeType.S).build();
    }

    private static KeySchemaElement hash(String name) {
        return KeySchemaElement.builder().attributeName(name).keyType(KeyType.HASH).build();
    }
}
