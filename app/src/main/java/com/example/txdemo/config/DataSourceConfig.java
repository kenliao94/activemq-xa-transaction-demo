package com.example.txdemo.config;

import org.postgresql.xa.PGXADataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import javax.sql.XADataSource;

/**
 * Exposes a PostgreSQL XA-capable DataSource.
 *
 * The narayana-spring-boot-starter detects this XADataSource bean and wraps
 * it in a NarayanaDataSourceBean so that every connection obtained from it
 * is automatically enlisted in the active JTA transaction.
 */
@Configuration
public class DataSourceConfig {

    @Value("${db.server:db}")
    private String server;

    @Value("${db.port:5432}")
    private int port;

    @Value("${db.name:txdemo}")
    private String dbName;

    @Value("${db.user:txuser}")
    private String user;

    @Value("${db.password:txpass}")
    private String password;

    @Bean
    @Primary
    public XADataSource xaDataSource() {
        PGXADataSource ds = new PGXADataSource();
        ds.setServerName(server);
        ds.setPortNumber(port);
        ds.setDatabaseName(dbName);
        ds.setUser(user);
        ds.setPassword(password);
        return ds;
    }
}
