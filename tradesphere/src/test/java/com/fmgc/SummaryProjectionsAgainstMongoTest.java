package com.fmgc;

import com.bnagritech.tradesphere.TradeSphereApplication;
import com.bnagritech.tradesphere.common.enums.OutletStatus;
import com.bnagritech.tradesphere.outlet.model.Outlet;
import com.bnagritech.tradesphere.outlet.repository.OutletFilter;
import com.bnagritech.tradesphere.outlet.repository.OutletRepository;
import com.bnagritech.tradesphere.product.model.Product;
import com.bnagritech.tradesphere.product.repository.ProductRepository;
import com.bnagritech.tradesphere.visit.model.Visit;
import com.bnagritech.tradesphere.visit.repository.VisitFilter;
import com.bnagritech.tradesphere.visit.repository.VisitRepository;
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Runs the summary-list queries (which leave out big fields) against a real MongoDB, using the same test
 * database and dummy settings as TradeSphereApplicationTests. It inserts rows marked with a random tag and
 * deletes them afterwards. Without a local MongoDB it is skipped.
 */
@SpringBootTest(classes = TradeSphereApplication.class)
@TestPropertySource(properties = {
        "MONGO_URI=mongodb://localhost:27017/tradesphere_test",
        "JWT_SECRET=context-test-only-jwt-secret-0123456789",
        "MAIL_TENANT_ID=test",
        "MAIL_CLIENT_ID=test",
        "MAIL_CLIENT_SECRET=test",
        "MAIL_FROM=test@example.com",
        "MAIL_USERNAME=test",
        "MAIL_PASSWORD=test",
        "PUBLIC_KEY=test-public-key",
        "PRIVATE_KEY=test-private-key",
        "IMAGEKIT_URL_ENDPOINT=https://ik.example.invalid"
})
class SummaryProjectionsAgainstMongoTest {

    private static final String VISIT_DAY = "2099-01-01";

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private OutletRepository outletRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private VisitRepository visitRepository;

    private final String tag = "IT-SUMMARY-" + UUID.randomUUID();

    @BeforeAll
    static void requireLocalMongoDb() {
        assumeTrue(isListening("localhost", 27017), "No MongoDB on localhost:27017; start one to run this test");
    }

    @AfterEach
    void removeTheRowsThisTestAdded() {
        mongoTemplate.getCollection("outlets").deleteMany(new Document("outletCode", tag));
        mongoTemplate.getCollection("products").deleteMany(new Document("skuCode", tag));
        mongoTemplate.getCollection("visits").deleteMany(new Document("userId", tag));
    }

    @Test
    void outletSummaryQueriesWorkAndLeaveOutHistoryAndFeedback() {
        mongoTemplate.getCollection("outlets").insertOne(new Document("outletCode", tag)
                .append("name", tag)
                .append("beatId", tag)
                .append("status", "ACTIVE")
                .append("statusHistory", List.of(new Document("status", "ACTIVE")))
                .append("feedbackAndStock", new Document("feedback", "kept")));

        Outlet inBeat = outletRepository.findSummariesByBeatIdAndStatus(tag, OutletStatus.ACTIVE).get(0);
        assertEquals(tag, inBeat.getOutletCode());
        assertTrue(inBeat.getStatusHistory().isEmpty());
        assertNull(inBeat.getFeedbackAndStock());

        assertTrue(outletRepository.findAllSummaries().stream()
                .anyMatch(o -> tag.equals(o.getOutletCode())));

        List<Outlet> searched = outletRepository.searchSummaries(keywordFilter());
        assertEquals(1, searched.size());
        assertTrue(searched.get(0).getStatusHistory().isEmpty());

        // The full search (used by nothing in lists) still returns everything
        Outlet full = outletRepository.search(keywordFilter()).get(0);
        assertEquals(1, full.getStatusHistory().size());
        assertEquals("kept", full.getFeedbackAndStock().getFeedback());
    }

    @Test
    void productSummaryQueryWorksAndLeavesOutPriceHistory() {
        mongoTemplate.getCollection("products").insertOne(new Document("skuCode", tag)
                .append("name", tag)
                .append("status", "ACTIVE")
                .append("priceHistory", List.of(new Document("remarks", "old price"))));

        Product listed = productRepository.findAllSummaries().stream()
                .filter(p -> tag.equals(p.getSkuCode()))
                .findFirst()
                .orElseThrow();
        assertEquals(tag, listed.getName());
        assertTrue(listed.getPriceHistory().isEmpty());

        assertEquals(1, productRepository.findBySkuCode(tag).orElseThrow().getPriceHistory().size());
    }

    @Test
    void visitSummaryQueriesWorkAndLeaveOutTheTrackAndStatusHistory() {
        mongoTemplate.getCollection("visits").insertOne(new Document("visitId", tag)
                .append("userId", tag)
                .append("visitDay", VISIT_DAY)
                .append("status", "PLANNED")
                .append("trackPoints", List.of(new Document("latitude", 26.85).append("longitude", 80.95)))
                .append("statusHistory", List.of(new Document("status", "PLANNED"))));

        List<Visit> dayVisits = visitRepository.findSummariesByUserIdAndVisitDay(tag, VISIT_DAY);
        assertEquals(1, dayVisits.size());
        assertTrue(dayVisits.get(0).getTrackPoints().isEmpty());
        assertTrue(dayVisits.get(0).getStatusHistory().isEmpty());

        List<Visit> searched = visitRepository.searchSummaries(
                new VisitFilter(null, tag, null, null, null, VISIT_DAY, VISIT_DAY));
        assertEquals(1, searched.size());
        assertTrue(searched.get(0).getTrackPoints().isEmpty());

        // The detail lookup still returns the track
        assertEquals(1, visitRepository.findByVisitId(tag).orElseThrow().getTrackPoints().size());
    }

    @Test
    void refCheckLoadsOnlyTheIdAndOutletCodeOfEachOutlet() {
        mongoTemplate.getCollection("outlets").insertOne(new Document("outletCode", tag)
                .append("name", tag)
                .append("status", "ACTIVE")
                .append("statusHistory", List.of(new Document("status", "ACTIVE")))
                .append("feedbackAndStock", new Document("feedback", "kept")));

        List<Outlet> found = outletRepository.findIdAndOutletCodeOnly(List.of("no-such-id"), List.of(tag));

        assertEquals(1, found.size());
        assertEquals(tag, found.get(0).getOutletCode());
        assertNotNull(found.get(0).getId());
        assertNull(found.get(0).getName());
        assertTrue(found.get(0).getStatusHistory().isEmpty());
        assertNull(found.get(0).getFeedbackAndStock());
    }

    @Test
    void attendanceQueryLeavesOutTheTrackButKeepsTheOutletCheckIns() {
        mongoTemplate.getCollection("visits").insertOne(new Document("visitId", tag)
                .append("userId", tag)
                .append("visitDay", VISIT_DAY)
                .append("status", "COMPLETED")
                .append("trackPoints", List.of(new Document("latitude", 26.85).append("longitude", 80.95)))
                .append("statusHistory", List.of(new Document("status", "COMPLETED")))
                .append("outletVisits", List.of(new Document("outletCode", tag)
                        .append("status", "COMPLETED")
                        .append("checkIn", new Document("time", new java.util.Date())))));

        VisitFilter filter = new VisitFilter(null, tag, null, null, null, VISIT_DAY, VISIT_DAY);
        List<Visit> attendance = visitRepository.searchAttendance(filter, 0, 25);

        assertEquals(1, attendance.size());
        Visit row = attendance.get(0);
        assertTrue(row.getTrackPoints().isEmpty());
        assertTrue(row.getStatusHistory().isEmpty());
        assertEquals(1, row.getOutletVisits().size());
        assertEquals(tag, row.getOutletVisits().get(0).getOutletCode());
        assertNotNull(row.getOutletVisits().get(0).getCheckIn());
        assertEquals(1, visitRepository.countAttendance(filter));
    }

    private OutletFilter keywordFilter() {
        return new OutletFilter(null, tag, null, null, null, null, null, null, null, 10);
    }

    private static boolean isListening(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 1000);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
