package fr.cineresa.paiements.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "payments")
public class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long reservationId;

    @Column(name = "idempotency_key", unique = true, length = 128)
    private String idempotencyKey;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal montant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentMethod moyen;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus statut;

    protected Payment() {
    }

    public Payment(Long reservationId, String idempotencyKey, BigDecimal montant,
                   PaymentMethod moyen, PaymentStatus statut) {
        this.reservationId = reservationId;
        this.idempotencyKey = idempotencyKey;
        this.montant = montant;
        this.moyen = moyen;
        this.statut = statut;
    }

    public void refund() {
        if (statut != PaymentStatus.ENCAISSE) {
            throw new IllegalStateException("Seul un paiement encaissé peut être remboursé");
        }
        statut = PaymentStatus.REMBOURSE;
    }

    public Long getId() {
        return id;
    }

    public Long getReservationId() {
        return reservationId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public BigDecimal getMontant() {
        return montant;
    }

    public PaymentMethod getMoyen() {
        return moyen;
    }

    public PaymentStatus getStatut() {
        return statut;
    }
}
