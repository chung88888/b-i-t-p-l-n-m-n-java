package com.gymmanagement.commerce.food;

import static com.gymmanagement.common.SqlWrite.insert;
import static com.gymmanagement.commerce.food.FoodDtos.*;
import static com.gymmanagement.commerce.food.FoodOrderStore.utc;

import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.finance.InvoiceStore;
import com.gymmanagement.members.MemberDirectory;
import com.gymmanagement.membership.ClubHours;
import com.gymmanagement.settings.ClubSettings;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class FoodOrders {

    private static final String FILTER = """
        WHERE (:memberId IS NULL OR o.member_id=:memberId)
          AND (:owner IS NULL OR m.user_id=:owner)
          AND (:status IS NULL OR o.status=:status)
          AND (:fromAt IS NULL OR o.created_at >= :fromAt)
          AND (:toAt IS NULL OR o.created_at < :toAt)
        """;
    private static final Map<State, State> NEXT = Map.of(
        State.CONFIRMED, State.PREPARING, State.PREPARING, State.READY, State.READY, State.COMPLETED);
    private static final LocalDate MIN_DATE = LocalDate.of(1900, 1, 1);
    private static final LocalDate MAX_DATE = LocalDate.of(9998, 12, 31);
    private static final Instant PICKUP_LIMIT = MAX_DATE.plusDays(1).atStartOfDay(ClubHours.ZONE).toInstant();

    private final JdbcClient db;
    private final Clock clock;
    private final FoodCatalog catalog;
    private final FoodOrderStore orders;
    private final InvoiceStore invoices;
    private final MemberDirectory members;
    private final ClubSettings club;

    FoodOrders(JdbcClient db, Clock clock, FoodCatalog catalog, FoodOrderStore orders, InvoiceStore invoices,
               MemberDirectory members, ClubSettings club) {
        this.db = db;
        this.clock = clock;
        this.catalog = catalog;
        this.orders = orders;
        this.invoices = invoices;
        this.members = members;
        this.club = club;
    }

    @Transactional(readOnly = true)
    public PageResponse<Order> list(PhaseActor actor, Long memberId, State status, LocalDate from, LocalDate to,
                                    int page, int size) {
        Long owner = null;
        if (!FoodOrderStore.canManage(actor)) {
            if (!actor.has("ROLE_MEMBER")) {
                throw forbidden();
            }
            owner = actor.userId();
            if (memberId != null) {
                Long linkedUser = members.find(memberId).userId();
                if (!owner.equals(linkedUser)) {
                    throw FoodOrderStore.missing();
                }
            }
        }
        int offset = PageResponse.offset(page, size);
        if (memberId != null && memberId <= 0 || !validDate(from) || !validDate(to)
                || from != null && to != null && from.isAfter(to)) {
            throw invalid("Bộ lọc đơn đồ ăn không hợp lệ.");
        }
        LocalDateTime fromAt = startUtc(from);
        LocalDateTime toAt = startUtc(to == null ? null : to.plusDays(1));
        long total = filter(db.sql("SELECT COUNT(*) FROM food_orders o JOIN members m ON m.id=o.member_id " + FILTER),
            memberId, owner, status, fromAt, toAt).query(Long.class).single();
        var results = filter(db.sql(FoodOrderStore.ORDER_ROWS + FILTER
                + " ORDER BY o.created_at DESC,o.id DESC LIMIT :limit OFFSET :offset"),
            memberId, owner, status, fromAt, toAt)
            .param("limit", size).param("offset", offset).query(FoodOrderStore::map).list()
            .stream().map(orders::result).toList();
        return PageResponse.of(results, page, size, total);
    }

    @Transactional(readOnly = true)
    public Order get(long id, PhaseActor actor) {
        requireRole(actor);
        var row = orders.get(id);
        FoodOrderStore.requireRead(row, actor);
        return orders.result(row);
    }

    @Transactional
    public Order create(OrderWrite input, PhaseActor actor) {
        requireRole(actor);
        long memberId = memberFor(input.memberId(), actor);
        MemberDirectory.Identity member = members.lock(memberId);
        if (!FoodOrderStore.canManage(actor) && !member.ownedBy(actor.userId())) {
            throw MemberDirectory.notFound();
        }
        if (!member.status().equals("ACTIVE")) {
            throw conflict("MEMBER_INACTIVE", "Hội viên đang ngừng hoạt động.");
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        Instant pickup = input.pickupAt().truncatedTo(ChronoUnit.MICROS);
        validatePickup(pickup, now);
        var quantities = new TreeMap<Long, Integer>();
        for (LineWrite line : input.items()) {
            if (quantities.putIfAbsent(id(line.foodItemId()), line.quantity()) != null) {
                throw invalid("Mỗi món chỉ xuất hiện một lần trong giỏ.");
            }
        }
        var items = new TreeMap<Long, Item>();
        BigDecimal amount = BigDecimal.ZERO;
        for (var entry : quantities.entrySet()) {
            long food = entry.getKey();
            int count = entry.getValue();
            db.sql("SELECT id FROM food_items WHERE id=:id FOR UPDATE").param("id", food).query(Long.class)
                .optional().orElseThrow(() -> missing("Không tìm thấy món ăn."));
            Item item = catalog.item(food);
            if (!item.isAvailable()) {
                throw conflict("FOOD_ITEM_UNAVAILABLE", "Món " + item.name() + " đã ngừng bán.");
            }
            if (item.stockQuantity() != null && item.stockQuantity() < count) {
                throw conflict("INSUFFICIENT_STOCK", "Món " + item.name() + " không đủ số lượng.");
            }
            items.put(food, item);
            amount = amount.add(new BigDecimal(item.priceVnd()).multiply(BigDecimal.valueOf(count)));
        }
        if (amount.precision() > 19) {
            throw invalid("Tổng đơn vượt giới hạn thanh toán.");
        }

        long order = insert(db.sql("""
            INSERT INTO food_orders(member_id,created_by_user_id,order_no,pickup_at,status,status_changed_at)
            VALUES (:member,:actor,:code,:pickup,'PENDING',:now)
            """).param("member", memberId).param("actor", actor.userId()).param("code", "MON-" + UUID.randomUUID())
            .param("pickup", utc(pickup)).param("now", utc(now)));
        for (var entry : items.entrySet()) {
            Item item = entry.getValue();
            db.sql("""
                INSERT INTO food_order_details
                    (food_order_id,food_item_id,food_name,unit_price,quantity,calories,protein_g,carbs_g,fat_g)
                VALUES (:order,:item,:name,:price,:count,:calories,:protein,:carbs,:fat)
                """).param("order", order).param("item", entry.getKey())
                .param("name", item.name()).param("price", new BigDecimal(item.priceVnd()))
                .param("count", quantities.get(entry.getKey())).param("calories", item.calories()).param("protein", item.proteinG())
                .param("carbs", item.carbohydrateG()).param("fat", item.fatG()).update();
        }
        invoices.openOrder(order, "FOOD", amount, now);
        return orders.result(orders.get(order));
    }

    @Transactional
    public Order transition(long orderId, Change input, PhaseActor actor) {
        if (!FoodOrderStore.canManage(actor)) {
            throw forbidden();
        }
        var order = orders.lock(orderId);
        if (NEXT.get(order.status()) != input.toStatus()) {
            throw conflict("ILLEGAL_TRANSITION", "Không thể chuyển đơn đồ ăn sang trạng thái đã chọn.");
        }
        orders.change(order, input.toStatus(), actor.userId(), clock.instant(), input.reason());
        return orders.result(orders.get(orderId));
    }

    @Transactional
    public Order cancel(long orderId, Cancel input, PhaseActor actor) {
        requireRole(actor);
        FoodOrderStore.requireRead(orders.get(orderId), actor);
        var invoice = invoices.forOrder(orderId, "FOOD").orElseThrow(FoodOrderStore::missing);
        long invoiceId = id(invoice.id());
        db.sql("SELECT id FROM invoices WHERE id=:id FOR UPDATE").param("id", invoiceId)
            .query(Long.class).optional().orElseThrow(FoodOrderStore::missing);
        var order = orders.lock(orderId);
        if (order.status() == State.CANCELLED) {
            return orders.result(order);
        }
        if (order.status() != State.PENDING) {
            throw conflict("ILLEGAL_TRANSITION", "Chỉ có thể hủy đơn đồ ăn chưa thanh toán.");
        }
        invoices.voidUnpaid(invoiceId);
        orders.change(order, State.CANCELLED, actor.userId(), clock.instant(), input == null ? null : input.reason());
        return orders.result(orders.get(orderId));
    }

    private long memberFor(String supplied, PhaseActor actor) {
        if (FoodOrderStore.canManage(actor)) {
            if (supplied == null) {
                throw invalid("Vui lòng chọn hội viên nhận đồ ăn.");
            }
            return id(supplied);
        }
        long own = db.sql("SELECT id FROM members WHERE user_id=:user AND status <> 'ARCHIVED'")
            .param("user", actor.userId()).query(Long.class).optional().orElseThrow(MemberDirectory::notFound);
        if (supplied != null && id(supplied) != own) {
            throw MemberDirectory.notFound();
        }
        return own;
    }

    private void validatePickup(Instant pickup, Instant now) {
        if (!pickup.isAfter(now) || !pickup.isBefore(PICKUP_LIMIT)) {
            throw invalid("Giờ nhận đồ ăn phải ở tương lai và trong phạm vi ngày hợp lệ.");
        }
        var local = pickup.atZone(ClubHours.ZONE);
        int minute = local.getHour() * 60 + local.getMinute();
        int weekday = local.getDayOfWeek().getValue();
        boolean open = club.hours().stream().anyMatch(window -> window.weekday() == weekday
            && ClubHours.parseMinute(window.opensAt()) <= minute && minute < ClubHours.parseMinute(window.closesAt()));
        if (!open) {
            throw invalid("Giờ nhận đồ ăn phải trong khung giờ mở cửa.");
        }
    }

    private static JdbcClient.StatementSpec filter(JdbcClient.StatementSpec sql, Long memberId, Long owner,
                                                   State status, LocalDateTime fromAt, LocalDateTime toAt) {
        return sql.param("memberId", memberId).param("owner", owner).param("status", status == null ? null : status.name())
            .param("fromAt", fromAt).param("toAt", toAt);
    }

    private static boolean validDate(LocalDate date) {
        return date == null || (!date.isBefore(MIN_DATE) && !date.isAfter(MAX_DATE));
    }

    private static LocalDateTime startUtc(LocalDate date) {
        return date == null ? null : utc(date.atStartOfDay(ClubHours.ZONE).toInstant());
    }

    private static void requireRole(PhaseActor actor) {
        if (!FoodOrderStore.canManage(actor) && !actor.has("ROLE_MEMBER")) {
            throw forbidden();
        }
    }
}
