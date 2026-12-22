package tn.esprit.autoloc.fidelite.messaging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import tn.esprit.autoloc.fidelite.entity.Role;
import tn.esprit.autoloc.fidelite.exception.BusinessException;
import tn.esprit.autoloc.fidelite.messaging.event.RideCompletedEvent;
import tn.esprit.autoloc.fidelite.service.RideParticipantService;
import tn.esprit.autoloc.fidelite.service.RideSettlementService;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RideCompletedListenerTest {

    @Mock RideParticipantService participants;
    @Mock RideSettlementService settlement;
    @InjectMocks RideCompletedListener listener;

    private static RideCompletedEvent event() {
        return new RideCompletedEvent("e1", "42", "drv", List.of("1", "2"));
    }

    @Test
    void registersParticipantsThenSettlesTheRide() {
        listener.onRideCompleted(event());

        verify(participants).register("42", "1", Role.PASSENGER);
        verify(participants).register("42", "2", Role.PASSENGER);
        verify(participants).register("42", "drv", Role.DRIVER);
        verify(settlement).settle("42");
    }

    @Test
    void ignoresBusinessErrorsThatReplayingCouldNotFix() {
        when(settlement.settle("42")).thenThrow(new BusinessException(HttpStatus.CONFLICT, "aucun passager"));

        assertDoesNotThrow(() -> listener.onRideCompleted(event()));
    }

    @Test
    void rethrowsWhenADependencyIsDownSoRabbitRetries() {
        when(settlement.settle("42")).thenThrow(new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Trajets down"));

        assertThrows(BusinessException.class, () -> listener.onRideCompleted(event()));
    }
}