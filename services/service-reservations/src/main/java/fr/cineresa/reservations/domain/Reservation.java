package fr.cineresa.reservations.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "reservations")
public class Reservation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(length = 254)
    private String userEmail;

    @Column(name = "idempotency_key", unique = true, length = 128)
    private String idempotencyKey;

    @Column(nullable = false)
    private Long projectionId;

    @Column(nullable = false)
    private int nombrePlaces;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal montant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ReservationStatus statut;

    @Column(unique = true, length = 30)
    private String codeQR;

    private Long paymentId;

    @Column(nullable = false, unique = true, updatable = false)
    private UUID inventoryOperationId;

    @Column(nullable = false)
    private boolean placesLiberees;

    protected Reservation() {
    }

    public Reservation(Long userId, String userEmail, Long projectionId, int nombrePlaces, BigDecimal montant,
                       UUID inventoryOperationId, String idempotencyKey) {
        this.userId = userId;
        this.userEmail = userEmail;
        this.idempotencyKey = idempotencyKey;
        this.projectionId = projectionId;
        this.nombrePlaces = nombrePlaces;
        this.montant = montant;
        this.inventoryOperationId = inventoryOperationId;
        this.statut = ReservationStatus.EN_ATTENTE_PAIEMENT;
    }

    public void confirm(Long paymentId, String codeQR) {
        if (statut != ReservationStatus.EN_ATTENTE_PAIEMENT) {
            throw new IllegalStateException("Seule une réservation en attente peut être confirmée");
        }
        this.paymentId = paymentId;
        this.codeQR = codeQR;
        this.statut = ReservationStatus.CONFIRMEE;
    }

    public void cancel() {
        if (statut == ReservationStatus.REMBOURSEE) {
            throw new IllegalStateException("Une réservation remboursée ne peut pas être annulée");
        }
        if (statut != ReservationStatus.ANNULEE) {
            statut = ReservationStatus.ANNULEE;
        }
    }

    public void markSeatsReleased() {
        placesLiberees = true;
    }

    public void markRefunded() {
        if (statut != ReservationStatus.ANNULEE) {
            throw new IllegalStateException("Une réservation doit être annulée avant d'être remboursée");
        }
        statut = ReservationStatus.REMBOURSEE;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getUserEmail() {
        return userEmail;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void recordUserEmail(String userEmail) {
        this.userEmail = userEmail;
    }

    public Long getProjectionId() {
        return projectionId;
    }

    public int getNombrePlaces() {
        return nombrePlaces;
    }

    public BigDecimal getMontant() {
        return montant;
    }

    public ReservationStatus getStatut() {
        return statut;
    }

    public String getCodeQR() {
        return codeQR;
    }

    public Long getPaymentId() {
        return paymentId;
    }

    public UUID getInventoryOperationId() {
        return inventoryOperationId;
    }

    public boolean isPlacesLiberees() {
        return placesLiberees;
    }
}
