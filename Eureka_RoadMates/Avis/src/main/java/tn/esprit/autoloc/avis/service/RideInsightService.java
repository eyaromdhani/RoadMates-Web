package tn.esprit.autoloc.avis.service;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tn.esprit.autoloc.avis.client.InterServiceCallExecutor;
import tn.esprit.autoloc.avis.client.ReservationClient;
import tn.esprit.autoloc.avis.client.TrajetsClient;
import tn.esprit.autoloc.avis.client.dto.RideDto;
import tn.esprit.autoloc.avis.client.dto.RideIndexDto;
import tn.esprit.autoloc.avis.client.dto.VehicleDto;
import tn.esprit.autoloc.avis.dto.RankedRideDto;
import tn.esprit.autoloc.avis.dto.RideReliabilityDto;
import tn.esprit.autoloc.avis.entity.TrustScore;
import tn.esprit.autoloc.avis.exception.RemoteServiceUnavailableException;
import tn.esprit.autoloc.avis.repository.TrustScoreRepository;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadPoolExecutor;

@Slf4j
@Service
@RequiredArgsConstructor
public class RideInsightService {

    private static final int MAX_RESULTS = 20;

    private final TrajetsClient trajetsClient;
    private final ReservationClient reservationClient;
    private final InterServiceCallExecutor interServiceCallExecutor;
    private final TrustScoreRepository trustScoreRepository;
    private final ThreadPoolExecutor dashboardExecutor;

    @Value("${rides.excluded-statuses:CANCELLED,ANNULE}")
    private List<String> excludedStatuses;

    // F2 : fiabilité d'un trajet (MS Trajets)
    public RideReliabilityDto getReliability(String rideId) {
        RideDto ride = interServiceCallExecutor.execute(
                "trajets", "GET /api/rides/" + rideId, () -> trajetsClient.getRide(rideId));
        VehicleDto vehicle = fetchVehicle(ride.getVehicleId());
        Optional<TrustScore> ts = ride.getDriverId() == null
                ? Optional.empty()
                : trustScoreRepository.findById(ride.getDriverId());

        return RideReliabilityDto.builder()
                .rideId(ride.getId())
                .fromCity(ride.getFromCity())
                .toCity(ride.getToCity())
                .departure(ride.getDepartureDatetime())
                .rideStatus(ride.getStatus())
                .driverId(ride.getDriverId())
                .vehicle(vehicle)
                .trustScore(ts.map(TrustScore::getScore).orElse(null))
                .averageRating(ts.map(TrustScore::getAverageRating).orElse(null))
                .reviewCount(ts.map(TrustScore::getReviewCount).orElse(0))
                .level(TrustLevel.of(ts.orElse(null)))
                .build();
    }

    // F3 : recherche classée par réputation (MS Réservation + MS Trajets)
    public List<RankedRideDto> searchRanked(String departure, String arrival, int seats, Double minScore) {
        List<RideIndexDto> found = interServiceCallExecutor.execute(
                "reservation", "GET /search/rides/find",
                () -> reservationClient.findRides(departure, arrival, seats));

        List<CompletableFuture<Optional<RankedRideDto>>> futures = found.stream()
                .limit(MAX_RESULTS)
                .map(r -> CompletableFuture.supplyAsync(() -> toRanked(r, minScore), dashboardExecutor))
                .toList();

        return futures.stream()
                .map(CompletableFuture::join)
                .flatMap(Optional::stream)
                .sorted(Comparator.comparing(RankedRideDto::getDriverScore,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private Optional<RankedRideDto> toRanked(RideIndexDto indexed, Double minScore) {
        // Le MS Trajets fait foi : on écarte les trajets annulés ou terminés
        RideDto source = null;
        try {
            source = interServiceCallExecutor.execute(
                    "trajets", "GET /api/rides/" + indexed.getId(),
                    () -> trajetsClient.getRide(indexed.getId()));
        } catch (FeignException | RemoteServiceUnavailableException e) {
            log.warn("Trajet {} non vérifié dans le MS Trajets : {}", indexed.getId(), e.getMessage());
        }
        if (source != null && isExcluded(source.getStatus())) {
            return Optional.empty();
        }

        String driverId = indexed.getDriverUuid();
        if (driverId == null && source != null) {
            driverId = source.getDriverId();
        }
        TrustScore ts = driverId == null ? null
                : trustScoreRepository.findById(driverId).orElse(null);

        if (minScore != null && (ts == null || ts.getScore() < minScore)) {
            return Optional.empty();
        }

        VehicleDto vehicle = source == null ? null : fetchVehicle(source.getVehicleId());

        return Optional.of(RankedRideDto.builder()
                .rideId(indexed.getId())
                .driverId(driverId)
                .departure(indexed.getDeparture())
                .arrival(indexed.getArrival())
                .departAt(indexed.getDepartAt())
                .price(indexed.getPrice())
                .seatsLeft(indexed.getSeatsLeft())
                .vehicle(vehicle)
                .driverScore(ts == null ? null : ts.getScore())
                .reviewCount(ts == null ? 0 : ts.getReviewCount())
                .level(TrustLevel.of(ts))
                .build());
    }

    private boolean isExcluded(String status) {
        if (status == null) return false;
        return excludedStatuses.stream().anyMatch(s -> s.trim().equalsIgnoreCase(status));
    }

    // Les infos véhicule sont facultatives : une panne ne doit pas bloquer la réponse
    private VehicleDto fetchVehicle(String vehicleId) {
        if (vehicleId == null) return null;
        try {
            return interServiceCallExecutor.execute(
                    "trajets", "GET /api/vehicles/" + vehicleId,
                    () -> trajetsClient.getVehicle(vehicleId));
        } catch (FeignException | RemoteServiceUnavailableException e) {
            log.warn("Véhicule {} indisponible : {}", vehicleId, e.getMessage());
            return null;
        }
    }
}