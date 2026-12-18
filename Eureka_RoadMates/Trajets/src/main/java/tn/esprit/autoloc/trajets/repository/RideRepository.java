package tn.esprit.autoloc.trajets.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.autoloc.trajets.entity.Ride;
import tn.esprit.autoloc.trajets.entity.RideStatus;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface RideRepository extends JpaRepository<Ride, Long> {
    List<Ride> findByDriverId(UUID driverId);
    List<Ride> findByFromCityIgnoreCaseAndToCityIgnoreCase(String fromCity, String toCity);

    /** Trajets actifs d'un conducteur dans une fenêtre horaire (détection de chevauchement). */
    List<Ride> findByDriverIdAndStatusInAndDepartureDatetimeBetween(
            UUID driverId, Collection<RideStatus> statuses, LocalDateTime from, LocalDateTime to);
}