package tn.esprit.autoloc.avis.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tn.esprit.autoloc.avis.client.InterServiceCallExecutor;
import tn.esprit.autoloc.avis.client.ReservationClient;
import tn.esprit.autoloc.avis.client.TrajetsClient;
import tn.esprit.autoloc.avis.client.dto.BookingDto;
import tn.esprit.autoloc.avis.client.dto.RideDto;
import tn.esprit.autoloc.avis.dto.DriverDashboardDto;
import tn.esprit.autoloc.avis.dto.RideStatsDto;
import tn.esprit.autoloc.avis.entity.Review;
import tn.esprit.autoloc.avis.entity.TrustScore;
import tn.esprit.autoloc.avis.repository.ReviewRepository;
import tn.esprit.autoloc.avis.repository.TrustScoreRepository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DriverDashboardService {

    private static final double LOW_RATING_THRESHOLD = 3.0;

    private final TrajetsClient trajetsClient;
    private final ReservationClient reservationClient;
    private final InterServiceCallExecutor interServiceCallExecutor;
    private final ReviewRepository reviewRepository;
    private final TrustScoreRepository trustScoreRepository;
    private final ThreadPoolExecutor dashboardExecutor;

    @Value("${bookings.dashboard.counted-statuses:TERMINEE,CONFIRMEE,CONFIRMED,COMPLETED}")
    private List<String> countedStatuses;

    public DriverDashboardDto getDashboard(String driverId) {
        List<RideDto> rides = interServiceCallExecutor.execute(
                "trajets", "GET /api/rides/driver/" + driverId,
                () -> trajetsClient.getRidesByDriver(driverId));
        List<RideStatsDto> stats = new ArrayList<>();

        int totalOffered = 0;
        int totalBooked = 0;
        int totalReviews = 0;

        Map<String, List<BookingDto>> bookingsByRide = fetchBookingsByRide(rides);
        List<String> rideIds = rides.stream().map(RideDto::getId).toList();
        List<Review> driverReviews = rideIds.isEmpty()
                ? List.of()
                : reviewRepository.findByRideIdInAndRevieweeId(rideIds, driverId);
        Map<String, List<Review>> reviewsByRide = driverReviews
                .stream()
                .collect(Collectors.groupingBy(Review::getRideId));

        for (RideDto ride : rides) {
            int seatsTotal = ride.getSeatsTotal() == null ? 0 : ride.getSeatsTotal();

            List<BookingDto> bookings = bookingsByRide.getOrDefault(ride.getId(), List.of());
            int booked = bookings.stream()
                    .filter(this::isCountedBooking)
                    .mapToInt(b -> b.getSeats() == null ? 0 : b.getSeats())
                    .sum();

            List<Review> reviews = reviewsByRide.getOrDefault(ride.getId(), List.of());
            Double avg = reviews.isEmpty() ? null
                    : round(reviews.stream().mapToInt(Review::getRating).average().orElse(0));

            totalOffered += seatsTotal;
            totalBooked += booked;
            totalReviews += reviews.size();

            stats.add(RideStatsDto.builder()
                    .rideId(ride.getId())
                    .fromCity(ride.getFromCity())
                    .toCity(ride.getToCity())
                    .departure(ride.getDepartureDatetime())
                    .seatsTotal(seatsTotal)
                    .seatsBooked(booked)
                    .fillRate(seatsTotal > 0 ? round(booked * 100.0 / seatsTotal) : 0)
                    .reviewCount(reviews.size())
                    .averageRating(avg)
                    .flagged(avg != null && avg < LOW_RATING_THRESHOLD)
                    .build());
        }

        stats.sort(Comparator.comparing(RideStatsDto::getAverageRating,
                Comparator.nullsLast(Comparator.reverseOrder())));

        TrustScore ts = trustScoreRepository.findById(driverId).orElse(null);

        return DriverDashboardDto.builder()
                .driverId(driverId)
                .trustScore(ts == null ? null : ts.getScore())
                .level(TrustLevel.of(ts))
                .totalRides(rides.size())
                .totalSeatsOffered(totalOffered)
                .totalSeatsBooked(totalBooked)
                .globalFillRate(totalOffered > 0 ? round(totalBooked * 100.0 / totalOffered) : 0)
                .totalReviews(totalReviews)
                .rides(stats)
                .build();
    }

    private Map<String, List<BookingDto>> fetchBookingsByRide(List<RideDto> rides) {
        Map<String, List<BookingDto>> bookingsByRide = new HashMap<>();
        int parallelism = Math.max(1, dashboardExecutor.getMaximumPoolSize());

        for (int start = 0; start < rides.size(); start += parallelism) {
            List<RideDto> batch = rides.subList(start, Math.min(start + parallelism, rides.size()));
            List<CompletableFuture<List<BookingDto>>> futures = batch.stream()
                    .map(ride -> CompletableFuture.supplyAsync(
                            () -> interServiceCallExecutor.execute(
                                    "reservation",
                                    "GET /bookings?rideId=" + ride.getId(),
                                    () -> reservationClient.getBookingsByRide(ride.getId())),
                            dashboardExecutor))
                    .toList();

            for (int i = 0; i < futures.size(); i++) {
                try {
                    bookingsByRide.put(batch.get(i).getId(), futures.get(i).join());
                } catch (CompletionException e) {
                    futures.forEach(future -> future.cancel(true));
                    if (e.getCause() instanceof RuntimeException runtimeException) {
                        throw runtimeException;
                    }
                    throw e;
                }
            }
        }
        return bookingsByRide;
    }

    private boolean isCountedBooking(BookingDto booking) {
        return booking.getStatus() != null && countedStatuses.stream()
                .anyMatch(status -> status.trim().equalsIgnoreCase(booking.getStatus().trim()));
    }

    private double round(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}