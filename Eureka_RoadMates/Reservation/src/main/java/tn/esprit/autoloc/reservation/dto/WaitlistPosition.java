package tn.esprit.autoloc.reservation.dto;

public record WaitlistPosition(Long id, Long trajetId, int position, int size, int seats, int seatsAhead,
                               Double priorityScore, String chance) {
}
