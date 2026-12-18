package tn.esprit.autoloc.fidelite.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.esprit.autoloc.fidelite.config.FideliteRules;
import tn.esprit.autoloc.fidelite.dto.RideSettlementResult;
import tn.esprit.autoloc.fidelite.dto.RideSettlementResult.Outcome;
import tn.esprit.autoloc.fidelite.entity.RideParticipant;
import tn.esprit.autoloc.fidelite.entity.Role;
import tn.esprit.autoloc.fidelite.entity.PointTransaction;
import tn.esprit.autoloc.fidelite.entity.TransactionType;
import tn.esprit.autoloc.fidelite.exception.BusinessException;
import tn.esprit.autoloc.fidelite.integration.adapter.AvisAdapter;
import tn.esprit.autoloc.fidelite.integration.adapter.TrajetsAdapter;
import tn.esprit.autoloc.fidelite.integration.dto.RideDto;
import tn.esprit.autoloc.fidelite.integration.dto.TrustScoreDto;
import tn.esprit.autoloc.fidelite.repository.PointTransactionRepository;
import tn.esprit.autoloc.fidelite.repository.RideParticipantRepository;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RideSettlementServiceTest {

    @Mock TrajetsAdapter trajets;
    @Mock AvisAdapter avis;
    @Mock RideParticipantRepository participantRepository;
    @Mock RideParticipantService participantService;
    @Mock PointTransactionRepository transactionRepository;
    @Mock LoyaltyService loyaltyService;
    @Spy FideliteRules rules = new FideliteRules();
    @InjectMocks RideSettlementService service;

    private static RideDto ride(String status) {
        return new RideDto("42", "drv", status, "Tunis", "Sfax", null);
    }

    private static List<RideParticipant> participants() {
        return List.of(
                new RideParticipant(null, "42", "p1", Role.PASSENGER),
                new RideParticipant(null, "42", "p2", Role.PASSENGER),
                new RideParticipant(null, "42", "drv", Role.DRIVER));
    }

    @Test
    void awardsBaseDriverAndTrustBonuses() {
        when(trajets.getRideOrFail("42")).thenReturn(ride("COMPLETED"));
        when(participantRepository.findByRideId("42")).thenReturn(participants());
        when(avis.findTrustScore("drv")).thenReturn(Optional.of(new TrustScoreDto("drv", 4.6, 10)));

        RideSettlementResult result = service.settle("42");

        // passagers : 10 ; conducteur : 10 + 2 passagers x 2 = 14, +20 % (note >= 4.5) = +3 -> 17
        assertEquals(37, result.totalPointsAwarded());
        verify(loyaltyService).earnPoints("p1", "42", TransactionType.RIDE_COMPLETED,
                RideSettlementService.settlementEventId("42", "p1"), 10);
        verify(loyaltyService).earnPoints("drv", "42", TransactionType.RIDE_COMPLETED,
                RideSettlementService.settlementEventId("42", "drv"), 17);
        assertEquals("Tunis -> Sfax", result.route());
    }

    @Test
    void refusesRideNotCompleted() {
        when(trajets.getRideOrFail("42")).thenReturn(ride("PUBLISHED"));

        assertThrows(BusinessException.class, () -> service.settle("42"));
        verifyNoInteractions(loyaltyService);
    }

    @Test
    void isIdempotent() {
        when(trajets.getRideOrFail("42")).thenReturn(ride("COMPLETED"));
        when(participantRepository.findByRideId("42")).thenReturn(participants());
        when(transactionRepository.findByEventId(any())).thenReturn(Optional.of(new PointTransaction()));

        RideSettlementResult result = service.settle("42");

        assertEquals(0, result.totalPointsAwarded());
        assertTrue(result.entries().stream().allMatch(e -> e.outcome() == Outcome.ALREADY_SETTLED));
        verify(loyaltyService, never()).earnPoints(any(), any(), any(), any(), anyInt());
    }

    @Test
    void skipsDriverInconsistentWithTrajets() {
        when(trajets.getRideOrFail("42")).thenReturn(ride("COMPLETED"));
        when(participantRepository.findByRideId("42")).thenReturn(List.of(
                new RideParticipant(null, "42", "p1", Role.PASSENGER),
                new RideParticipant(null, "42", "impostor", Role.DRIVER)));

        RideSettlementResult result = service.settle("42");

        assertEquals(10, result.totalPointsAwarded());
        assertTrue(result.entries().stream()
                .anyMatch(e -> e.userId().equals("impostor") && e.outcome() == Outcome.SKIPPED));
    }
}
