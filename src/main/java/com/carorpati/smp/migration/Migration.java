package com.carorpati.smp.migration;

import com.carorpati.smp.database.DatabaseType;

import java.sql.Connection;
import java.sql.SQLException;

public interface Migration {
    int version();
    String description();
    void apply(Connection connection, DatabaseType type) throws SQLException;
}
