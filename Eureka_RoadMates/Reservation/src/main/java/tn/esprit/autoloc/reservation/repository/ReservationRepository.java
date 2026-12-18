package tn.esprit.autoloc.reservation.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.autoloc.reservation.entity.Reservation;
import tn.esprit.autoloc.reservation.entity.Status;

import java.time.LocalDateTime;
import java.util.List;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    List<Reservation> findByPassengerId(Long passengerId);
    List<Reservation> findByRideId(Long rideId);
    // par id du trajet dans le ms Trajets (et non l'id local de IndexTrajet)
    List<Reservation> findByRide_TrajetId(Long trajetId);
    List<Reservation> findByRideIdAndStatusOrderByPriorityScoreDescRequestedAtAsc(Long rideId, Status status);
    long countByPassengerIdAndLateCancellationTrueAndCancelledAtAfter(Long passengerId, LocalDateTime after);
    List<Reservation> findByStatusAndExpiresAtBefore(Status status, LocalDateTime now);

    // Places occupées = réservations confirmées + blocages EN_ATTENTE encore valides
    @Query("""
           select coalesce(sum(r.seats), 0) from Reservation r
           where r.ride.id = :rideId
             and (r.status = :confirmed or (r.status = :pending and r.expiresAt > :now))
           """)
    long countOccupiedSeats(@Param("rideId") Long rideId,
                            @Param("confirmed") Status confirmed,
                            @Param("pending") Status pending,
                            @Param("now") LocalDateTime now);

    // Réservations "actives" d'un passager (pour les contrôles doublon / chevauchement)
    @Query("""
           select r from Reservation r
           where r.passengerId = :passengerId
             and (r.status = :confirmed or (r.status = :pending and r.expiresAt > :now))
           """)
    List<Reservation> findActiveByPassenger(@Param("passengerId") Long passengerId,
                                            @Param("confirmed") Status confirmed,
                                            @Param("pending") Status pending,
                                            @Param("now") LocalDateTime now);

}