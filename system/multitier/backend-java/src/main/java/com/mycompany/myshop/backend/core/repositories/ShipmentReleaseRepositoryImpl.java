package com.mycompany.myshop.backend.core.repositories;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;

// Plain SQL in a transaction of its own, apart from JPA: the request's persistence context still holds
// the order that could not be saved, and a JPA transaction would write it on commit.
class ShipmentReleaseRepositoryImpl implements ShipmentReleaseRepository {

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    ShipmentReleaseRepositoryImpl(DataSource dataSource) {
        this.jdbcTemplate = new JdbcTemplate(dataSource);
        this.transactionTemplate = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @Override
    public void releaseUnlessShippedWith(String orderNumber, String trackingNumber, Runnable cancel) {
        transactionTemplate.executeWithoutResult(status -> {
            // One statement locks the row until the commit, checks it and moves the version on.
            var unshipped = jdbcTemplate.update("UPDATE orders SET version = version + 1 WHERE order_number = ? "
                    + "AND (tracking_number IS NULL OR tracking_number <> ?)", orderNumber, trackingNumber);
            if (unshipped == 1) {
                cancel.run();
            }
        });
    }
}
