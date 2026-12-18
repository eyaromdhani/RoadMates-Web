package tn.esprit.autoloc.reservation.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class IndexTrajet {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true)
    private Long trajetId;

    private Long driverId;
    private UUID driverUuid;
    private String departure;
    private String arrival;
    private LocalDateTime departAt;
    private double price;
    private int seatsLeft;
    private Integer seatsTotal;
    private String status;

    @OneToMany(mappedBy = "ride")
    @JsonIgnore
    private List<Reservation> reservations = new ArrayList<>();
}