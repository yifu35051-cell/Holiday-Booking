package com.holidaybooking.backend.support;

import org.springframework.beans.factory.support.DefaultSingletonBeanRegistry;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ConfigurableApplicationContext;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;

/** Runs existing database tests when the dedicated test MySQL is reachable only over TCP. */
final class MySqlTcpTestDatabase {
    private static final String HOST = "jdbc:mysql://127.0.0.1:13307/";
    private static final String OPTIONS =
            "?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&connectTimeout=4000";

    private MySqlTcpTestDatabase() {}

    static void initialize(ConfigurableApplicationContext context, String rootPassword) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String schema = "holiday_booking_test_" + suffix;
        String user = "hbjunit_" + suffix;
        String password = UUID.randomUUID().toString();
        String account = "'" + user + "'@'%'";
        try (var db =
                        DriverManager.getConnection(
                                HOST + "holiday_booking" + OPTIONS, "root", rootPassword);
                var sql = db.createStatement()) {
            sql.executeUpdate(
                    "create database "
                            + schema
                            + " character set utf8mb4 collate utf8mb4_0900_ai_ci");
            sql.executeUpdate("create user " + account + " identified by '" + password + "'");
            sql.executeUpdate("grant all privileges on " + schema + ".* to " + account);
        } catch (SQLException failure) {
            cleanup(rootPassword, schema, account);
            throw new IllegalStateException(
                    "Failed to prepare the isolated MySQL test schema", failure);
        }

        // Register cleanup before refresh so a migration or context failure also releases the
        // schema.
        ((DefaultSingletonBeanRegistry) context.getBeanFactory())
                .registerDisposableBean(
                        "temporaryMySqlSchema", () -> cleanup(rootPassword, schema, account));
        TestPropertyValues.of(
                        "spring.datasource.url=" + HOST + schema + OPTIONS,
                        "spring.datasource.username=" + user,
                        "spring.datasource.password=" + password,
                        "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
                        "spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect",
                        "booking.bootstrap-email=",
                        "booking.bootstrap-password=",
                        "booking.jobs-enabled=false",
                        "booking.payment-mode=mock",
                        "booking.email-mode=log")
                .applyTo(context.getEnvironment());
    }

    private static void cleanup(String rootPassword, String schema, String account) {
        try (var db =
                        DriverManager.getConnection(
                                HOST + "holiday_booking" + OPTIONS, "root", rootPassword);
                var sql = db.createStatement()) {
            sql.executeUpdate("drop database if exists " + schema);
            sql.executeUpdate("drop user if exists " + account);
        } catch (SQLException failure) {
            System.err.println("Could not clean isolated MySQL test schema " + schema);
        }
    }
}
