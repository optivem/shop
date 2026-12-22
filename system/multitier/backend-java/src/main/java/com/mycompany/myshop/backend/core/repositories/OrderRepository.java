package com.mycompany.myshop.backend.core.repositories;

import com.mycompany.myshop.backend.core.entities.Order;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {
    Optional<Order> findByOrderNumber(String orderNumber);

    // Asks the database, not the entities already loaded: whether the order was stored with this shipment.
    boolean existsByOrderNumberAndTrackingNumber(String orderNumber, String trackingNumber);

    // One conditional UPDATE instead of read-then-save: two views of the same order can both learn of the
    // delivery, and neither may fail on the version check. It still moves the version on, so a write
    // that read the order before the delivery conflicts as usual.
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Order o SET o.status = OrderStatus.DELIVERED, o.version = o.version + 1 "
            + "WHERE o.orderNumber = :orderNumber AND o.status = OrderStatus.SHIPPED")
    int deliverIfShipped(@Param("orderNumber") String orderNumber);

    List<Order> findBySku(String sku);

    // Order history is read one page at a time: each list query below takes the page (LIMIT/OFFSET)
    // and has a COUNT twin over the same predicate. The sort ends on id, so rows that share a
    // timestamp keep one order across pages.

    @Query("SELECT o FROM Order o ORDER BY o.orderTimestamp DESC, o.id DESC")
    List<Order> findPage(Pageable pageable);

    @Query("SELECT o FROM Order o WHERE o.owner = :owner ORDER BY o.orderTimestamp DESC, o.id DESC")
    List<Order> findPageByOwner(@Param("owner") String owner, Pageable pageable);

    long countByOwner(String owner);

    // The order-number search is a substring match on LOWER(order_number), which no b-tree index
    // can serve, so it scans the (owner-filtered) orders. Accepted for a teaching dataset; the fix,
    // if it is ever needed, is a pg_trgm GIN index or a prefix-only search on an indexed LOWER().
    @Query("SELECT o FROM Order o WHERE LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :orderNumber, '%')) ORDER BY o.orderTimestamp DESC, o.id DESC")
    List<Order> findPageByOrderNumberContaining(@Param("orderNumber") String orderNumber, Pageable pageable);

    @Query("SELECT COUNT(o) FROM Order o WHERE LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :orderNumber, '%'))")
    long countByOrderNumberContaining(@Param("orderNumber") String orderNumber);

    @Query("SELECT o FROM Order o WHERE o.owner = :owner AND LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :orderNumber, '%')) ORDER BY o.orderTimestamp DESC, o.id DESC")
    List<Order> findPageByOwnerAndOrderNumberContaining(@Param("owner") String owner, @Param("orderNumber") String orderNumber, Pageable pageable);

    @Query("SELECT COUNT(o) FROM Order o WHERE o.owner = :owner AND LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :orderNumber, '%'))")
    long countByOwnerAndOrderNumberContaining(@Param("owner") String owner, @Param("orderNumber") String orderNumber);

    // The admin customer filter matches owner_name exactly (idx_orders_owner_name serves it).

    @Query("SELECT o FROM Order o WHERE o.ownerName = :ownerName ORDER BY o.orderTimestamp DESC, o.id DESC")
    List<Order> findPageByOwnerName(@Param("ownerName") String ownerName, Pageable pageable);

    long countByOwnerName(String ownerName);

    @Query("SELECT o FROM Order o WHERE o.ownerName = :ownerName AND LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :orderNumber, '%')) ORDER BY o.orderTimestamp DESC, o.id DESC")
    List<Order> findPageByOwnerNameAndOrderNumberContaining(@Param("ownerName") String ownerName, @Param("orderNumber") String orderNumber, Pageable pageable);

    @Query("SELECT COUNT(o) FROM Order o WHERE o.ownerName = :ownerName AND LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :orderNumber, '%'))")
    long countByOwnerNameAndOrderNumberContaining(@Param("ownerName") String ownerName, @Param("orderNumber") String orderNumber);

    // The customers the admin filter offers: every username that has placed an order, A to Z.
    // Unpaged by design -- one row per customer, not per order.
    @Query("SELECT DISTINCT o.ownerName FROM Order o WHERE o.ownerName IS NOT NULL ORDER BY o.ownerName")
    List<String> findDistinctOwnerNames();
}
