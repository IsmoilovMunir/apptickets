package com.surnekev.ticketing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.ConcertSession;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.SeatCategory;
import com.surnekev.ticketing.domain.SeatStatus;
import com.surnekev.ticketing.dto.SeatStatusChangeEvent;
import com.surnekev.ticketing.repository.ConcertRepository;
import com.surnekev.ticketing.repository.ConcertSessionRepository;
import com.surnekev.ticketing.repository.SeatCategoryRepository;
import com.surnekev.ticketing.repository.SeatRepository;
import com.surnekev.ticketing.service.ConcertSessionService;
import com.surnekev.ticketing.websocket.SeatEventPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        // Миграции рассчитаны на существующую базу, поэтому пустую схему создаёт Hibernate.
        "spring.flyway.enabled=false",
        "telegram.bot-token=",
        "telegram.polling=false",
        "mail.enabled=false"
})
class PublicSeatFlowTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> "");
    }

    @LocalServerPort
    int port;

    @Autowired
    TestRestTemplate http;
    @Autowired
    ConcertRepository concertRepository;
    @Autowired
    ConcertSessionRepository sessionRepository;
    @Autowired
    ConcertSessionService concertSessionService;
    @Autowired
    SeatEventPublisher seatEventPublisher;
    @Autowired
    DataSource dataSource;
    @Autowired
    SeatRepository seatRepository;
    @Autowired
    SeatCategoryRepository categoryRepository;
    @Autowired
    StringRedisTemplate redis;

    @Test
    void draftSellsAfterPublishing() {
        Concert concert = draft();
        concertSessionService.createDefault(concert);
        publish(concert);

        assertThat(concertSessionService.listPublic(concert.getId())).hasSize(1);
        assertThat(hold(concert).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void migrationOpensHiddenSingleSession() {
        Concert concert = draft();
        ConcertSession session = concertSessionService.createDefault(concert);
        session.setPublished(false);
        sessionRepository.save(session);
        publish(concert);
        assertThat(hold(concert).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V27__publish_single_sessions.sql"))
                .execute(dataSource);

        assertThat(hold(concert).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void anonymousBuyerReceivesSeatStatusesButCannotSendThem() throws Exception {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        StompSession session = client.connectAsync("ws://localhost:" + port + "/ws-seat-status",
                new StompSessionHandlerAdapter() {
                }).get(10, TimeUnit.SECONDS);
        try {
            String topic = "/topic/concert/77/seat-status";
            BlockingQueue<String> received = new LinkedBlockingQueue<>();
            session.subscribe(topic, new StompFrameHandler() {
                @Override
                public Type getPayloadType(StompHeaders headers) {
                    return byte[].class;
                }

                @Override
                public void handleFrame(StompHeaders headers, Object payload) {
                    received.add(new String((byte[]) payload, StandardCharsets.UTF_8));
                }
            });

            String first = null;
            for (int attempt = 0; attempt < 20 && first == null; attempt++) {
                seatEventPublisher.publishSeatStatus(77L,
                        new SeatStatusChangeEvent(5L, SeatStatus.AVAILABLE, SeatStatus.HELD, null));
                first = received.poll(500, TimeUnit.MILLISECONDS);
            }
            assertThat(first).contains("\"seatId\":5");

            session.send(topic, "forged".getBytes(StandardCharsets.UTF_8));
            assertThat(received.poll(2, TimeUnit.SECONDS)).isNotEqualTo("forged");
            assertThat(received).doesNotContain("forged");
        } finally {
            session.disconnect();
            client.stop();
        }
    }

    @Test
    void failedCheckoutLeavesSeatFreeForNextBuyer() {
        Concert concert = concertWithOneSeat();
        ResponseEntity<String> failed = reserve(concert, "+79990000001", "first@example.com", "NO-SUCH-CODE");
        assertThat(failed.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(redis.hasKey("seat:" + seatOf(concert).getId())).isFalse();

        assertThat(reserve(concert, "+79990000002", "second@example.com", null).getStatusCode().is2xxSuccessful()).isTrue();
    }

    @Test
    void staleLockDoesNotBlockFreeSeat() {
        Concert concert = concertWithOneSeat();
        redis.opsForValue().set("seat:" + seatOf(concert).getId(), UUID.randomUUID().toString());

        assertThat(reserve(concert, "+79990000003", "third@example.com", null).getStatusCode().is2xxSuccessful()).isTrue();
    }

    @Test
    void repeatedSubmitReturnsSameReservationAndOthersAreRejected() throws Exception {
        Concert concert = concertWithOneSeat();
        ResponseEntity<String> first = reserve(concert, "+79990000004", "fourth@example.com", null);
        ResponseEntity<String> repeated = reserve(concert, "+79990000004", "fourth@example.com", null);
        ResponseEntity<String> stranger = reserve(concert, "+79990000005", "fourth@example.com", null);

        assertThat(repeated.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(reservationId(repeated)).isEqualTo(reservationId(first));
        assertThat(stranger.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(stranger.getBody()).contains("Эти места уже заняты");
    }

    private Concert concertWithOneSeat() {
        Concert concert = draft();
        publish(concert);
        ConcertSession session = concertSessionService.createDefault(concert);
        SeatCategory category = categoryRepository.save(SeatCategory.builder()
                .name("Тест " + UUID.randomUUID())
                .priceCents(100_000)
                .colorHex("#112233")
                .build());
        seatRepository.save(Seat.builder()
                .concert(concert)
                .session(session)
                .tableNumber(1)
                .chairNumber(1)
                .category(category)
                .status(SeatStatus.AVAILABLE)
                .build());
        return concert;
    }

    private Seat seatOf(Concert concert) {
        return seatRepository.findAllByConcertId(concert.getId()).get(0);
    }

    private ResponseEntity<String> reserve(Concert concert, String phone, String email, String promoCode) {
        Map<String, Object> body = new HashMap<>();
        body.put("concertId", concert.getId());
        body.put("seatIds", List.of(seatOf(concert).getId()));
        body.put("buyerName", "Тест");
        body.put("buyerPhone", phone);
        body.put("buyerEmail", email);
        body.put("promoCode", promoCode);
        return http.postForEntity("/api/reservations", body, String.class);
    }

    private String reservationId(ResponseEntity<String> response) throws Exception {
        return new ObjectMapper().readTree(response.getBody()).get("reservationId").asText();
    }

    private Concert draft() {
        return concertRepository.save(Concert.builder()
                .title("Черновик")
                .slug("draft-" + UUID.randomUUID())
                .concertDate(Instant.now())
                .published(false)
                .createdAt(Instant.now())
                .build());
    }

    private void publish(Concert concert) {
        concert.setPublished(true);
        concertRepository.save(concert);
    }

    private ResponseEntity<String> hold(Concert concert) {
        return http.postForEntity("/api/concerts/" + concert.getId() + "/selection-holds",
                Map.of("seatIds", List.of(), "danceFloorQuantity", 0), String.class);
    }
}
