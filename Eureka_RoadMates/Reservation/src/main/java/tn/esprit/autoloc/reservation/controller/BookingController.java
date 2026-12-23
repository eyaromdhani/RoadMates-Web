package tn.esprit.autoloc.reservation.controller;

import tn.esprit.autoloc.reservation.dto.BookingSummary;
import tn.esprit.autoloc.reservation.dto.CancellationResult;
import tn.esprit.autoloc.reservation.dto.WaitlistPosition;
import tn.esprit.autoloc.reservation.entity.*;
import tn.esprit.autoloc.reservation.service.ReservationService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/bookings")
public class BookingController {
    private final ReservationService service;

    public BookingController(ReservationService service) {
        this.service = service;
    }

    @GetMapping
    public List<Reservation> all() { return service.findAll(); }

    @GetMapping("/{id}")
    public Reservation one(@PathVariable Long id) { return service.findById(id); }

    @GetMapping("/passenger/{passengerId}")
    public List<Reservation> byPassenger(@PathVariable Long passengerId) {
        return service.findByPassenger(passengerId);
    }

    @GetMapping("/{id}/history")
    public List<HistoriqueStatut> history(@PathVariable Long id) {
        return service.historique(id);
    }

    // POST /bookings?rideId=1&passengerId=5&seats=2
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Reservation create(@RequestParam Long rideId,
                              @RequestParam Long passengerId,
                              @RequestParam int seats) {
        return service.create(rideId, passengerId, seats);
    }

    // PATCH /bookings/1/status?value=CONFIRMEE
    @PatchMapping("/{id}/status")
    public Reservation status(@PathVariable Long id, @RequestParam Status value) {
        return service.changeStatus(id, value);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) { service.delete(id); }

    // Utilisé par Trajets (modifier / annuler / démarrer / terminer un trajet)
    @GetMapping("/ride/{rideId}/summary")
    public BookingSummary summary(@PathVariable Long rideId) {
        return service.summary(rideId);
    }

    // POST /bookings/waitlist?rideId=5&passengerId=2&seats=1
    @PostMapping("/waitlist")
    @ResponseStatus(HttpStatus.CREATED)
    public WaitlistPosition joinWaitlist(@RequestParam Long rideId,
                                         @RequestParam Long passengerId,
                                         @RequestParam int seats) {
        return service.joinWaitlist(rideId, passengerId, seats);
    }

    // GET /bookings/waitlist/ride/5  -> file ordonnée
    @GetMapping("/waitlist/ride/{rideId}")
    public List<Reservation> waitlistOfRide(@PathVariable Long rideId) {
        return service.waitlistOfRide(rideId);
    }

    // GET /bookings/12/waitlist-position
    @GetMapping("/{id}/waitlist-position")
    public WaitlistPosition waitlistPosition(@PathVariable Long id) {
        return service.waitlistPosition(id);
    }

    // POST /bookings/12/confirm
    @PostMapping("/{id}/confirm")
    public Reservation confirm(@PathVariable Long id) {
        return service.confirm(id);
    }

    // POST /bookings/12/cancel
    @PostMapping("/{id}/cancel")
    public CancellationResult cancel(@PathVariable Long id) {
        return service.cancel(id);
    }

    // POST /bookings/12/reconfirm
    // Appelé par Paiement après blocage des fonds (escrow)
    @PostMapping("/{id}/payment-confirmed")
    public Reservation paymentConfirmed(@PathVariable Long id, @RequestParam java.util.UUID paymentId,
                                        @RequestParam java.math.BigDecimal amount) {
        return service.confirmPaid(id, paymentId, amount);
    }

    // Appelé par Paiement après remboursement
    @PostMapping("/{id}/payment-refunded")
    public Reservation paymentRefunded(@PathVariable Long id, @RequestParam java.math.BigDecimal amount) {
        return service.cancelRefunded(id, amount);
    }

    @PostMapping("/{id}/reconfirm")
    public Reservation reconfirm(@PathVariable Long id) {
        return service.reconfirm(id);
    }
}