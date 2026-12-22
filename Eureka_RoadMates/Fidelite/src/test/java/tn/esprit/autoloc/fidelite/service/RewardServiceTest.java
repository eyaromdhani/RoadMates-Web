package tn.esprit.autoloc.fidelite.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import tn.esprit.autoloc.fidelite.entity.Reward;
import tn.esprit.autoloc.fidelite.exception.BusinessException;
import tn.esprit.autoloc.fidelite.repository.RewardRepository;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RewardServiceTest {

    @Mock RewardRepository repository;
    @InjectMocks RewardService service;

    private static Reward reward(String name, int cost, String credit) {
        return new Reward(UUID.randomUUID(), name, cost, credit == null ? null : new BigDecimal(credit), true);
    }

    @Test
    void rejectsNegativeCostWhichWouldMintPoints() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.create(reward("Credit", -100, "10")));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        verify(repository, never()).save(any());
    }

    @Test
    void rejectsMissingOrNonPositiveCredit() {
        assertThrows(BusinessException.class, () -> service.create(reward("Credit", 50, null)));
        assertThrows(BusinessException.class, () -> service.create(reward("Credit", 50, "0")));
        verify(repository, never()).save(any());
    }

    @Test
    void createsAValidRewardAsANewRow() {
        Reward r = reward("Credit 10 DT", 100, "10");
        when(repository.save(r)).thenReturn(r);

        service.create(r);

        verify(repository).save(r);
        assertEquals(null, r.getId());
    }

    @Test
    void unknownRewardIsA404NotA500() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(java.util.Optional.empty());

        BusinessException e = assertThrows(BusinessException.class, () -> service.findById(id));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
    }
}