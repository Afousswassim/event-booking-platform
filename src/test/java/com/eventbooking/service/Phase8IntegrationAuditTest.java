package com.eventbooking.service;

import com.eventbooking.BaseJpaTest;
import com.eventbooking.model.*;
import com.eventbooking.repository.*;
import com.eventbooking.service.BookingRulesService.RuleUpdate;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.*;

/**
 * Suite d'intégration et de concurrence Phase 8 couvrant :
 * - Client ONLINE vs Agent GUICHET sur la dernière place
 * - Client ONLINE vs Client INVITATION sur la dernière place
 * - Deux utilisations simultanées d'une invitation limitée (maxUses=1)
 * - Deux réservations concurrentes sur le même quota VIP
 * - Deux validations simultanées du même QR Code
 * - Modification concurrente de capacité/règles pendant une réservation
 */
class Phase8IntegrationAuditTest extends BaseJpaTest {

    private record ThreadContext(
            EntityManager em,
            EventRepository evRepo,
            ReservationRepository resRepo,
            UserRepository uRepo,
            TicketRepository tRepo,
            BookingRulesRepository brRepo,
            InvitationRepository invRepo,
            PriorityAssignmentRepository priRepo,
            CategoryRepository catRepo,
            BookingRulesService brSvc,
            PriorityService priSvc,
            TicketService tSvc,
            ReservationService resSvc,
            EventService evSvc
    ) {
    }

    private ThreadContext newContext() {
        EntityManager tEm = emf.createEntityManager();
        EventRepository evRepo = new EventRepository();
        ReservationRepository resRepo = new ReservationRepository();
        UserRepository uRepo = new UserRepository();
        TicketRepository tRepo = new TicketRepository();
        BookingRulesRepository brRepo = new BookingRulesRepository();
        InvitationRepository invRepo = new InvitationRepository();
        PriorityAssignmentRepository priRepo = new PriorityAssignmentRepository();
        CategoryRepository catRepo = new CategoryRepository();

        for (Object r : List.of(evRepo, resRepo, uRepo, tRepo, brRepo, invRepo, priRepo, catRepo)) {
            injectEntityManager(r, tEm);
        }
        BookingRulesService brSvc = new BookingRulesService(brRepo, evRepo, resRepo);
        PriorityService priSvc = new PriorityService(priRepo, uRepo, evRepo, resRepo, brSvc, Clock.systemDefaultZone());
        TicketService tSvc = new TicketService(tRepo, resRepo, evRepo);
        ReservationService resSvc = new ReservationService(resRepo, evRepo, uRepo, brSvc, tSvc, invRepo, priSvc);
        EventService evSvc = new EventService(evRepo, catRepo, resRepo, brSvc, null);
        return new ThreadContext(tEm, evRepo, resRepo, uRepo, tRepo, brRepo, invRepo, priRepo, catRepo,
                brSvc, priSvc, tSvc, resSvc, evSvc);
    }

    @Test
    @DisplayName("Concurrence inter-canaux : ONLINE vs GUICHET, ONLINE vs INVITATION, et deux utilisations d'une invitation unique")
    void concurrentInterChannelLastSeatAndUniqueInvitation() throws Exception {
        final Long[] ids = new Long[7]; // admin, agent, c1, c2, evCounterVsOnline, evInvLastSeat, evInvLimit
        final String[] tokens = new String[2];

        doInTransaction(() -> {
            CategoryRepository cr = new CategoryRepository();
            EventRepository er = new EventRepository();
            UserRepository ur = new UserRepository();
            BookingRulesRepository br = new BookingRulesRepository();
            InvitationRepository ir = new InvitationRepository();
            PriorityAssignmentRepository pr = new PriorityAssignmentRepository();
            ReservationRepository rr = new ReservationRepository();
            for (Object r : List.of(cr, er, ur, br, ir, pr, rr)) injectEntityManager(r, em);

            User admin = new User("Admin P8", "adm8-" + UUID.randomUUID() + "@evently.ma", "h", Role.ADMIN);
            User agent = new User("Agent P8", "agt8-" + UUID.randomUUID() + "@evently.ma", "h", Role.AGENT);
            User c1 = new User("C1 P8", "c18-" + UUID.randomUUID() + "@evently.ma", "h", Role.CLIENT);
            User c2 = new User("C2 P8", "c28-" + UUID.randomUUID() + "@evently.ma", "h", Role.CLIENT);
            ur.save(admin); ur.save(agent); ur.save(c1); ur.save(c2);

            Category cat = cr.save(new Category("Audit-" + UUID.randomUUID().toString().substring(0, 6), null));
            LocalDateTime future = LocalDateTime.now().plusDays(15);
            Event ev1 = new Event("LastSeat Counter", "D", future, "Rabat", 1, new BigDecimal("100.00"), cat);
            ev1.setStatut(EventStatus.PUBLIE);
            er.save(ev1);
            Event ev2 = new Event("LastSeat Invite", "D", future, "Rabat", 1, new BigDecimal("100.00"), cat);
            ev2.setStatut(EventStatus.PUBLIE);
            er.save(ev2);
            Event ev3 = new Event("Limit Invite 1", "D", future, "Rabat", 5, new BigDecimal("100.00"), cat);
            ev3.setStatut(EventStatus.PUBLIE);
            er.save(ev3);

            BookingRulesService brSvc = new BookingRulesService(br, er, rr);
            RuleUpdate openAll = new RuleUpdate(true, 8, 0, true, 0, true, 8, true, 48, 5);
            brSvc.saveEventRules(ev1.getId(), openAll);
            brSvc.saveEventRules(ev2.getId(), openAll);
            brSvc.saveEventRules(ev3.getId(), openAll);

            PriorityService priSvc = new PriorityService(pr, ur, er, rr, brSvc, Clock.systemDefaultZone());
            InvitationService invSvc = new InvitationService(ir, er, rr, ur, brSvc, priSvc);
            tokens[0] = invSvc.createInvitation(admin.getId(), ev2.getId(), "LastSeat Inv", 2, 48).getToken();
            tokens[1] = invSvc.createInvitation(admin.getId(), ev3.getId(), "Unique Inv", 1, 48).getToken();

            ids[0] = admin.getId();
            ids[1] = agent.getId();
            ids[2] = c1.getId();
            ids[3] = c2.getId();
            ids[4] = ev1.getId();
            ids[5] = ev2.getId();
            ids[6] = ev3.getId();
        });

        // 1) ONLINE (c1) vs GUICHET (agent) sur dernière place (capacité 1)
        assertExactlyOneSuccess(() -> {
            ThreadContext ctx = newContext();
            try { runInTx(ctx.em(), () -> ctx.resSvc().reserver(ids[2], ids[4], 1)); return true; }
            finally { ctx.em().close(); }
        }, () -> {
            ThreadContext ctx = newContext();
            try { runInTx(ctx.em(), () -> ctx.resSvc().distribuerAuGuichet(ids[1], ids[4], null, "Walkin", null, null, 1)); return true; }
            finally { ctx.em().close(); }
        });

        // 2) ONLINE (c1) vs INVITATION (c2) sur dernière place (capacité 1)
        assertExactlyOneSuccess(() -> {
            ThreadContext ctx = newContext();
            try { runInTx(ctx.em(), () -> ctx.resSvc().reserver(ids[2], ids[5], 1)); return true; }
            finally { ctx.em().close(); }
        }, () -> {
            ThreadContext ctx = newContext();
            try { runInTx(ctx.em(), () -> ctx.resSvc().reserverViaInvitation(ids[3], tokens[0], 1)); return true; }
            finally { ctx.em().close(); }
        });

        // 3) Deux clients simultanés sur la même invitation limitée à maxUses=1
        assertExactlyOneSuccess(() -> {
            ThreadContext ctx = newContext();
            try { runInTx(ctx.em(), () -> ctx.resSvc().reserverViaInvitation(ids[2], tokens[1], 1)); return true; }
            finally { ctx.em().close(); }
        }, () -> {
            ThreadContext ctx = newContext();
            try { runInTx(ctx.em(), () -> ctx.resSvc().reserverViaInvitation(ids[3], tokens[1], 1)); return true; }
            finally { ctx.em().close(); }
        });

        em.clear();
        ReservationRepository rr = new ReservationRepository();
        injectEntityManager(rr, em);
        assertThat(rr.countReservedPlaces(ids[4])).isEqualTo(1);
        assertThat(rr.countReservedPlaces(ids[5])).isEqualTo(1);
        assertThat(rr.countReservedPlaces(ids[6])).isEqualTo(1);
    }

    @Test
    @DisplayName("Concurrence quotas VIP, double scan QR Code, et modification capacité vs réservation")
    void concurrentVipQuotaDoubleQrScanAndCapacityChange() throws Exception {
        final Long[] ids = new Long[5]; // v1, v2, std, evVip, evCap
        final String[] qrCode = new String[1];

        doInTransaction(() -> {
            CategoryRepository cr = new CategoryRepository();
            EventRepository er = new EventRepository();
            UserRepository ur = new UserRepository();
            BookingRulesRepository br = new BookingRulesRepository();
            PriorityAssignmentRepository pr = new PriorityAssignmentRepository();
            ReservationRepository rr = new ReservationRepository();
            TicketRepository tr = new TicketRepository();
            for (Object r : List.of(cr, er, ur, br, pr, rr, tr)) injectEntityManager(r, em);

            User admin = new User("Admin Q8", "aq8-" + UUID.randomUUID() + "@evently.ma", "h", Role.ADMIN);
            User v1 = new User("Vip1", "v1-" + UUID.randomUUID() + "@evently.ma", "h", Role.CLIENT);
            User v2 = new User("Vip2", "v2-" + UUID.randomUUID() + "@evently.ma", "h", Role.CLIENT);
            User std = new User("Std", "std-" + UUID.randomUUID() + "@evently.ma", "h", Role.CLIENT);
            ur.save(admin); ur.save(v1); ur.save(v2); ur.save(std);

            Category cat = cr.save(new Category("Q8-" + UUID.randomUUID().toString().substring(0, 6), null));
            LocalDateTime future = LocalDateTime.now().plusDays(12);
            // evVip: capacité 1 uniquement réservée au quota VIP (0 publique)
            Event evVip = new Event("Only 1 VIP", "D", future, "Tanger", 1, new BigDecimal("200.00"), cat);
            evVip.setStatut(EventStatus.PUBLIE);
            er.save(evVip);

            // evCap: capacité 2 -> réservation 2 places en concurrence avec réduction capacité à 1
            Event evCap = new Event("Cap Race", "D", future, "Tanger", 2, new BigDecimal("80.00"), cat);
            evCap.setStatut(EventStatus.PUBLIE);
            er.save(evCap);

            BookingRulesService brSvc = new BookingRulesService(br, er, rr);
            brSvc.saveEventRules(evVip.getId(), new RuleUpdate(true, 8, 0, true, 0, false, 8, false, 48, 1, true, 1, 0, 24));
            brSvc.saveEventRules(evCap.getId(), new RuleUpdate(true, 8, 0, true, 0));

            PriorityService priSvc = new PriorityService(pr, ur, er, rr, brSvc, Clock.systemDefaultZone());
            priSvc.assignPriority(admin.getId(), v1.getId(), evVip.getId(), PriorityLevel.VIP, null, null);
            priSvc.assignPriority(admin.getId(), v2.getId(), evVip.getId(), PriorityLevel.VIP, null, null);

            ReservationService resSvc = new ReservationService(rr, er, ur, brSvc, new TicketService(tr, rr, er), null, priSvc);
            // Pré-crée une réservation pour le test de double scan QR sur evCap? Utilisons un 3e événement dédié QR!
            Event evQr = new Event("QR Race", "D", future, "Fès", 5, new BigDecimal("50.00"), cat);
            evQr.setStatut(EventStatus.PUBLIE);
            er.save(evQr);
            brSvc.saveEventRules(evQr.getId(), new RuleUpdate(true, 8, 0, true, 0));
            Reservation qrRes = resSvc.reserver(std.getId(), evQr.getId(), 1);
            em.flush();
            qrCode[0] = tr.findByReservation(qrRes.getId()).getFirst().getCodeUnique();

            ids[0] = v1.getId();
            ids[1] = v2.getId();
            ids[2] = std.getId();
            ids[3] = evVip.getId();
            ids[4] = evCap.getId();
        });

        // 1) Deux VIP simultanés sur 1 place VIP
        assertExactlyOneSuccess(() -> {
            ThreadContext ctx = newContext();
            try { runInTx(ctx.em(), () -> ctx.resSvc().reserver(ids[0], ids[3], 1)); return true; }
            finally { ctx.em().close(); }
        }, () -> {
            ThreadContext ctx = newContext();
            try { runInTx(ctx.em(), () -> ctx.resSvc().reserver(ids[1], ids[3], 1)); return true; }
            finally { ctx.em().close(); }
        });

        // 2) Deux validations simultanées du même QR Code -> exactement 1 succès
        assertExactlyOneSuccess(() -> {
            ThreadContext ctx = newContext();
            try { runInTx(ctx.em(), () -> ctx.tSvc().validerTicket(qrCode[0])); return true; }
            finally { ctx.em().close(); }
        }, () -> {
            ThreadContext ctx = newContext();
            try { runInTx(ctx.em(), () -> ctx.tSvc().validerTicket(qrCode[0])); return true; }
            finally { ctx.em().close(); }
        });

        // 3) Réservation de 2 places vs réduction de capacité à 1 -> exactement 1 des 2 réussit, capacité jamais violée
        assertExactlyOneSuccess(() -> {
            ThreadContext ctx = newContext();
            try { runInTx(ctx.em(), () -> ctx.resSvc().reserver(ids[2], ids[4], 2)); return true; }
            finally { ctx.em().close(); }
        }, () -> {
            ThreadContext ctx = newContext();
            try {
                runInTx(ctx.em(), () -> {
                    Event loaded = ctx.evRepo().findByIdWithCategory(ids[4]);
                    Event payload = new Event(loaded.getTitre(), loaded.getDescription(), loaded.getDateDebut(),
                            loaded.getLieu(), 1, loaded.getPrix(), loaded.getCategory());
                    payload.setId(ids[4]);
                    ctx.evSvc().updateEvent(payload);
                });
                return true;
            } finally {
                ctx.em().close();
            }
        });

        em.clear();
        Event capAfter = em.find(Event.class, ids[4]);
        ReservationRepository rr = new ReservationRepository();
        injectEntityManager(rr, em);
        assertThat(rr.countReservedPlaces(ids[4])).isLessThanOrEqualTo(capAfter.getCapacite());
    }

    @FunctionalInterface
    private interface TxAction {
        void run() throws Exception;
    }

    @FunctionalInterface
    private interface BoolTask {
        boolean execute() throws Exception;
    }

    private static void runInTx(EntityManager tEm, TxAction action) throws Exception {
        EntityTransaction tx = tEm.getTransaction();
        tx.begin();
        try {
            action.run();
            tx.commit();
        } catch (Exception ex) {
            if (tx.isActive()) tx.rollback();
            throw ex;
        }
    }

    private static void assertExactlyOneSuccess(BoolTask t1, BoolTask t2) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger wins = new AtomicInteger(0);
        for (BoolTask task : List.of(t1, t2)) {
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    if (task.execute()) {
                        wins.incrementAndGet();
                    }
                } catch (Exception ignored) {
                }
            });
        }
        ready.await();
        start.countDown();
        pool.shutdown();
        while (!pool.isTerminated()) Thread.sleep(15);
        assertThat(wins.get()).isEqualTo(1);
    }
}
