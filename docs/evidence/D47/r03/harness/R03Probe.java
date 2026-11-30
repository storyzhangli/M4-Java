import java.sql.*;
public class R03Probe {
  public static void main(String[] a) throws Exception {
    try (Connection c = DriverManager.getConnection(
        "jdbc:postgresql://192.168.200.153:5432/spring_ai","postgres",System.getenv("PGVECTOR_DB_PASSWORD"));
         Statement s = c.createStatement()) {
      ResultSet r = s.executeQuery("SELECT count(*) n, min(metadata::text) sample FROM d47_vector_store");
      r.next();
      System.out.println("rows=" + r.getString("n"));
      String sm = r.getString("sample");
      System.out.println("sample=" + (sm == null ? "NULL" : sm.substring(0, Math.min(160, sm.length()))));
    }
  }
}
