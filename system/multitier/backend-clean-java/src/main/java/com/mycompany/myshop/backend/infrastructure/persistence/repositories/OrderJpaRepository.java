package com.mycompany.myshop.backend.infrastructure.persistence.repositories;

import com.mycompany.myshop.backend.domain.values.OrderStatus;
import com.mycompany.myshop.backend.infrastructure.persistence.entities.OrderJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;

@Repository
public interface OrderJpaRepository extends JpaRepository<OrderJpaEntity, Long> {
    Optional<OrderJpaEntity> findByOrderNumber(String orderNumber);

    // The version column is written only by the three statements below, so the entity does not map it.
    @Query(value = "SELECT version FROM orders WHERE order_number = :orderNumber", nativeQuery = true)
    long findVersion(@Param("orderNumber") String orderNumber);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE orders SET status = :status, tracking_number = :trackingNumber "
            + "WHERE order_number = :orderNumber AND status = :placed AND version = :version", nativeQuery = true)
    int storeShipment(@Param("orderNumber") String orderNumber, @Param("status") String status,
                      @Param("trackingNumber") String trackingNumber, @Param("placed") String placed,
                      @Param("version") long version);

    // One statement locks the row until the transaction ends, checks it and moves the version on.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE orders SET version = version + 1 WHERE order_number = :orderNumber "
            + "AND (tracking_number IS NULL OR tracking_number <> :trackingNumber)", nativeQuery = true)
    int moveVersionOnUnlessShippedWith(@Param("orderNumber") String orderNumber,
                                       @Param("trackingNumber") String trackingNumber);

    Optional<OrderJpaEntity> findByOrderNumberAndStatus(String orderNumber, OrderStatus status);

    // An existing Order can differ from the stored row in exactly two columns, because status and
    // trackingNumber are the only fields on the entity that are not final -- so updating an order is
    // updating those, and this can be one statement keyed on the natural key instead of a SELECT to
    // recover the surrogate id followed by a merge. If Order ever gains another mutable field, this
    // has to grow with it.
    //
    // Every transition starts from a placed order, so the status = :placed guard mirrors Order against
    // the row as it is now rather than as it was read: an order shipped, cancelled or delivered in the
    // meantime keeps its status and its tracking number.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE OrderJpaEntity o SET o.status = :status, o.trackingNumber = :trackingNumber "
            + "WHERE o.orderNumber = :orderNumber AND o.status = :placed")
    int updateMutableFields(@Param("orderNumber") String orderNumber, @Param("status") OrderStatus status,
                            @Param("trackingNumber") String trackingNumber, @Param("placed") OrderStatus placed);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE OrderJpaEntity o SET o.status = :delivered "
            + "WHERE o.orderNumber = :orderNumber AND o.status = :shipped")
    int deliverIfShipped(@Param("orderNumber") String orderNumber,
                         @Param("shipped") OrderStatus shipped, @Param("delivered") OrderStatus delivered);

    // One statement for the whole recall. The status = :placed guard mirrors Order.cancel(): only a
    // placed order can be cancelled, so the returned count means "placed orders this recall
    // cancelled", and re-running the recall is a no-op. flushAutomatically so a pending insert in the
    // same transaction is visible to the update; clearAutomatically so no entity already in the
    // persistence context keeps reporting the status it had before the update ran behind its back.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE OrderJpaEntity o SET o.status = :cancelled "
            + "WHERE o.sku = :sku AND o.status = :placed")
    int cancelOutstandingForSku(@Param("sku") String sku,
                                @Param("placed") OrderStatus placed,
                                @Param("cancelled") OrderStatus cancelled);

    // Same shape as cancelOutstandingForSku, over a time window instead of a SKU.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE OrderJpaEntity o SET o.status = :delivered "
            + "WHERE o.status = :placed AND o.orderTimestamp <= :cutoff")
    int deliverPlacedOlderThan(@Param("cutoff") Instant cutoff,
                               @Param("placed") OrderStatus placed,
                               @Param("delivered") OrderStatus delivered);
}
