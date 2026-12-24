package dev.horizon.brewery.core;

import java.io.File;
import java.sql.*;
import java.util.*;

public final class BreweryStore implements AutoCloseable {
    private final File file;
    private Connection connection;

    public BreweryStore(File file) {
        this.file = file;
    }

    public synchronized void open() throws SQLException {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new SQLException("Could not create database directory: " + parent);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA journal_mode=WAL");
            statement.execute("PRAGMA synchronous=NORMAL");
            statement.execute("PRAGMA busy_timeout=5000");
            statement.execute("""
                CREATE TABLE IF NOT EXISTS vessels (
                  world_uuid TEXT NOT NULL,
                  x INTEGER NOT NULL,
                  y INTEGER NOT NULL,
                  z INTEGER NOT NULL,
                  ingredients TEXT NOT NULL,
                  recipe_id TEXT,
                  yeast_id TEXT,
                  phase TEXT NOT NULL,
                  started_at INTEGER NOT NULL,
                  ready_at INTEGER NOT NULL,
                  quality REAL NOT NULL,
                  distillation_progress INTEGER NOT NULL DEFAULT 0,
                  PRIMARY KEY(world_uuid, x, y, z)
                )
                """);
        }

        // Safe in-place migration for databases created by earlier alpha builds.
        if (!hasColumn("vessels", "distillation_progress")) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("ALTER TABLE vessels ADD COLUMN distillation_progress INTEGER NOT NULL DEFAULT 0");
            }
        }
    }

    private boolean hasColumn(String table, String column) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet columns = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (columns.next()) {
                if (column.equalsIgnoreCase(columns.getString("name"))) return true;
            }
        }
        return false;
    }

    public synchronized List<VesselState> loadAll() throws SQLException {
        ensureOpen();
        List<VesselState> result = new ArrayList<>();
        List<String[]> malformedRows = new ArrayList<>();
        try (PreparedStatement query = connection.prepareStatement("SELECT * FROM vessels");
             ResultSet rows = query.executeQuery()) {
            while (rows.next()) {
                String worldText = rows.getString("world_uuid");
                int x = rows.getInt("x");
                int y = rows.getInt("y");
                int z = rows.getInt("z");
                try {
                    VesselState state = new VesselState(UUID.fromString(worldText), x, y, z,
                            decodeIngredients(rows.getString("ingredients")),
                            rows.getString("recipe_id"), rows.getString("yeast_id"),
                            VesselState.Phase.valueOf(rows.getString("phase")),
                            rows.getLong("started_at"), rows.getLong("ready_at"),
                            rows.getDouble("quality"), rows.getInt("distillation_progress"));
                    result.add(state);
                } catch (IllegalArgumentException malformed) {
                    // Defer cleanup until the ResultSet is closed; do not mutate a table being scanned.
                    malformedRows.add(new String[]{worldText, Integer.toString(x), Integer.toString(y), Integer.toString(z)});
                }
            }
        }
        if (!malformedRows.isEmpty()) {
            try (PreparedStatement delete = connection.prepareStatement(
                    "DELETE FROM vessels WHERE world_uuid=? AND x=? AND y=? AND z=?")) {
                for (String[] row : malformedRows) {
                    delete.setString(1, row[0]);
                    delete.setInt(2, Integer.parseInt(row[1]));
                    delete.setInt(3, Integer.parseInt(row[2]));
                    delete.setInt(4, Integer.parseInt(row[3]));
                    delete.addBatch();
                }
                delete.executeBatch();
            }
        }
        return result;
    }

    public synchronized void save(VesselState state) throws SQLException {
        ensureOpen();
        try (PreparedStatement statement = connection.prepareStatement("""
            INSERT INTO vessels(world_uuid,x,y,z,ingredients,recipe_id,yeast_id,phase,started_at,ready_at,quality,distillation_progress)
            VALUES(?,?,?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT(world_uuid,x,y,z) DO UPDATE SET
              ingredients=excluded.ingredients,
              recipe_id=excluded.recipe_id,
              yeast_id=excluded.yeast_id,
              phase=excluded.phase,
              started_at=excluded.started_at,
              ready_at=excluded.ready_at,
              quality=excluded.quality,
              distillation_progress=excluded.distillation_progress
            """)) {
            statement.setString(1, state.worldId().toString());
            statement.setInt(2, state.x());
            statement.setInt(3, state.y());
            statement.setInt(4, state.z());
            statement.setString(5, encodeIngredients(state.ingredients()));
            statement.setString(6, state.recipeId());
            statement.setString(7, state.yeastId());
            statement.setString(8, state.phase().name());
            statement.setLong(9, state.startedAt());
            statement.setLong(10, state.readyAt());
            statement.setDouble(11, state.quality());
            statement.setInt(12, state.distillationProgress());
            statement.executeUpdate();
        }
    }

    public synchronized void delete(UUID world, int x, int y, int z) throws SQLException {
        ensureOpen();
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM vessels WHERE world_uuid=? AND x=? AND y=? AND z=?")) {
            statement.setString(1, world.toString());
            statement.setInt(2, x);
            statement.setInt(3, y);
            statement.setInt(4, z);
            statement.executeUpdate();
        }
    }

    private String encodeIngredients(Map<String, Integer> ingredients) {
        return ingredients.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(java.util.stream.Collectors.joining(";"));
    }

    private Map<String, Integer> decodeIngredients(String value) {
        Map<String, Integer> result = new HashMap<>();
        if (value == null || value.isBlank()) return result;
        for (String token : value.split(";")) {
            String[] pair = token.split("=", 2);
            if (pair.length != 2) continue;
            try {
                int amount = Integer.parseInt(pair[1]);
                if (amount > 0) result.put(pair[0], amount);
            } catch (NumberFormatException ignored) { }
        }
        return result;
    }

    private void ensureOpen() throws SQLException {
        if (connection == null || connection.isClosed()) {
            throw new SQLException("Database connection is not open.");
        }
    }

    @Override
    public synchronized void close() throws SQLException {
        if (connection != null && !connection.isClosed()) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA wal_checkpoint(TRUNCATE)");
            }
            connection.close();
        }
    }
}
