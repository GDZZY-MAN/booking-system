package cn.shopbooking.booking;

import java.sql.DriverManager;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="SEAT_TEST_DB_URL",matches=".+")
class ServiceIntervalMigrationTest {
    @Test void existingServicesFollowDurationWithoutChangingOldBookings() throws Exception {
        String schema="interval_upgrade_"+UUID.randomUUID().toString().replace("-","");
        String url=System.getenv("SEAT_TEST_DB_URL"), user=System.getenv().getOrDefault("SEAT_TEST_DB_USER","shopbooking"), pass=System.getenv().getOrDefault("SEAT_TEST_DB_PASSWORD","");
        String scoped=url+(url.contains("?")?"&":"?")+"currentSchema="+schema+",public";
        try(var c=DriverManager.getConnection(url,user,pass);var s=c.createStatement()){s.execute("create schema "+schema);}
        try {
            Flyway.configure().dataSource(scoped,user,pass).defaultSchema(schema).target("20").load().migrate();
            try(var c=DriverManager.getConnection(scoped,user,pass);var s=c.createStatement()) {
                s.execute("insert into shop(name,slug) values('Legacy shop','interval-legacy')");
                s.execute("insert into employee(shop_id,name,active) values(1,'Employee',true)");
                s.execute("insert into service(shop_id,name,duration_minutes,active,price_mode,price_cents) values(1,'补习',60,true,'FIXED',10000)");
                s.execute("insert into booking(id,shop_id,employee_id,service_id,service_name,employee_name,starts_at,ends_at,customer_name,contact,status,request_key) values(gen_random_uuid(),1,1,1,'补习','Employee','2030-06-03T09:15:00+08:00','2030-06-03T10:15:00+08:00','Customer','Contact','CONFIRMED',gen_random_uuid())");
            }
            Flyway.configure().dataSource(scoped,user,pass).defaultSchema(schema).load().migrate();
            try(var c=DriverManager.getConnection(scoped,user,pass);var s=c.createStatement()) {
                try(var r=s.executeQuery("select duration_minutes,start_interval_minutes,price_cents from service")) {
                    assertTrue(r.next()); assertEquals(60,r.getInt(1)); assertNull(r.getObject(2)); assertEquals(10000,r.getInt(3));
                }
                try(var r=s.executeQuery("select starts_at,ends_at,status from booking")) {
                    assertTrue(r.next());
                    assertEquals(OffsetDateTime.parse("2030-06-03T09:15:00+08:00").toInstant(),r.getObject(1,OffsetDateTime.class).toInstant());
                    assertEquals(OffsetDateTime.parse("2030-06-03T10:15:00+08:00").toInstant(),r.getObject(2,OffsetDateTime.class).toInstant());
                    assertEquals("CONFIRMED",r.getString(3));
                }
            }
        } finally { try(var c=DriverManager.getConnection(url,user,pass);var s=c.createStatement()){s.execute("drop schema "+schema+" cascade");} }
    }
}
