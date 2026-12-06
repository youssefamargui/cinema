package fr.cineresa.contracts.kafka;

public final class SagaEventType {
    public static final String RESERVATION_REQUESTED = "reservation-requested";
    public static final String SEATS_RESERVED = "seats-reserved";
    public static final String SEATS_REJECTED = "seats-rejected";
    public static final String PAYMENT_REQUESTED = "payment-requested";
    public static final String PAYMENT_SUCCEEDED = "payment-succeeded";
    public static final String PAYMENT_FAILED = "payment-failed";
    public static final String RESERVATION_CONFIRMED = "reservation-confirmed";
    public static final String SCREENING_CANCELLED = "screening-cancelled";
    public static final String RESERVATION_CANCELLED = "reservation-cancelled";
    public static final String PAYMENT_REFUNDED = "payment-refunded";

    private SagaEventType() {
    }

    public static String topic(String eventType) {
        return "cineresa." + eventType;
    }

    public static String messageKey(SagaEvent event) {
        return event.type().equals(SCREENING_CANCELLED)
                ? String.valueOf(event.projectionId())
                : String.valueOf(event.reservationId());
    }
}
