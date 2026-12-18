package tn.esprit.autoloc.reservation.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReservationScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReservationScheduler.class);
    private final ReservationService service;

    public ReservationScheduler(ReservationService service) {
        this.service = service;
    }

    // A1 : vérifie régulièrement les blocages expirés
    @Scheduled(fixedDelayString = "${reservation.expiration.check-ms:60000}")
    public void expireHolds() {
        int count = service.expireOverdueHolds();
        if (count > 0) {
            log.info("A1 : {} réservation(s) expirée(s)", count);
        }
    }
}