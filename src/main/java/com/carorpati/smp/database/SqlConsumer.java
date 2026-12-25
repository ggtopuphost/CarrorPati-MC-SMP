package com.carorpati.smp.database;

import java.sql.Connection;
import java.sql.SQLException;

@FunctionalInterface
public interface SqlConsumer<R> {
    R apply(Connection connection) throws SQLException;
}
