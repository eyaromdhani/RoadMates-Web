package tn.esprit.autoloc.avis.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import feign.Feign;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.http.HttpMessageConverters;
import org.springframework.cloud.openfeign.support.SpringDecoder;
import org.springframework.cloud.openfeign.support.SpringEncoder;
import org.springframework.cloud.openfeign.support.SpringMvcContract;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import tn.esprit.autoloc.avis.client.dto.BookingDto;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ReservationClientContractTest {

    private static final WireMockServer WIREMOCK = new WireMockServer(wireMockConfig().dynamicPort());
    private static ReservationClient client;

    @BeforeAll
    static void startWireMockAndFeignClient() {
        WIREMOCK.start();
        ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
        HttpMessageConverters converters = new HttpMessageConverters(
                new MappingJackson2HttpMessageConverter(objectMapper));
        client = Feign.builder()
                .contract(new SpringMvcContract())
                .encoder(new SpringEncoder(() -> converters))
                .decoder(new SpringDecoder(() -> converters))
                .target(ReservationClient.class, "http://localhost:" + WIREMOCK.port());
    }

    @AfterAll
    static void stopWireMock() {
        WIREMOCK.stop();
    }

    @Test
    void decodesNestedRideAndCanonicalDriverUuidFromBookingResponse() {
        WIREMOCK.stubFor(get(urlEqualTo("/bookings/booking-42"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {
                                  "id": "booking-42",
                                  "passengerId": "passenger-7",
                                  "status": "TERMINEE",
                                  "seats": 2,
                                  "ride": {
                                    "id": "ride-9",
                                    "driverId": 15,
                                    "driverUuid": "11111111-1111-1111-1111-111111111111"
                                  }
                                }
                                """)));

        BookingDto booking = client.getBooking("booking-42");

        assertEquals("ride-9", booking.getRideId());
        assertEquals("11111111-1111-1111-1111-111111111111", booking.getDriverId());
        assertEquals("passenger-7", booking.getPassengerId());
        assertEquals("TERMINEE", booking.getStatus());
    }

    @Test
    void sendsRideIdAsQueryParameterWhenListingBookings() {
        WIREMOCK.stubFor(get(urlPathEqualTo("/bookings"))
                .withQueryParam("rideId", com.github.tomakehurst.wiremock.client.WireMock.equalTo("ride-9"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                [{
                                  "id": "booking-42",
                                  "status": "CONFIRMEE",
                                  "seats": 2,
                                  "ride": {"id": "ride-9", "driverUuid": "driver-uuid"}
                                }]
                                """)));

        var bookings = client.getBookingsByRide("ride-9");

        assertEquals(1, bookings.size());
        assertEquals("ride-9", bookings.get(0).getRideId());
        WIREMOCK.verify(getRequestedFor(urlPathEqualTo("/bookings"))
                .withQueryParam("rideId", com.github.tomakehurst.wiremock.client.WireMock.equalTo("ride-9")));
    }
}
