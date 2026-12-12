package ua.edu.sumdu.personnel.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/** Password stays in memory and is never written to a settings file. */
public record DatabaseConfig(String host, int port, String database, String username, String password)
        implements ConnectionFactory {
    static {
        // Recent PostgreSQL tzdata uses the canonical Kyiv name; older Windows JDK defaults may use Kiev.
        if ("Europe/Kiev".equals(java.util.TimeZone.getDefault().getID()))
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Kyiv"));
    }
    public DatabaseConfig {
        if (host == null || !host.matches("[A-Za-z0-9._-]+"))
            throw new IllegalArgumentException("Вкажіть коректну назву сервера або IPv4 адресу.");
        if (port < 1 || port > 65535) throw new IllegalArgumentException("Порт має бути від 1 до 65535.");
        if (database == null || !database.matches("[A-Za-z0-9_-]+"))
            throw new IllegalArgumentException("Назва бази може містити латинські літери, цифри, _ та -.");
        if (username == null || username.isBlank()) throw new IllegalArgumentException("Вкажіть користувача бази.");
    }
    @Override public Connection open() throws SQLException {
        Properties props = new Properties();
        props.setProperty("user", username);
        props.setProperty("password", password == null ? "" : password);
        props.setProperty("connectTimeout", "5");
        props.setProperty("socketTimeout", "20");
        props.setProperty("ApplicationName", "PersonnelVariant4");
        Connection connection = DriverManager.getConnection("jdbc:postgresql://" + host + ":" + port + "/" + database, props);
        try (var statement = connection.prepareStatement("SET search_path TO public")) { statement.execute(); }
        catch (SQLException exception) { connection.close(); throw exception; }
        return connection;
    }
    public String displayAddress() { return host + ":" + port + "/" + database; }
}
