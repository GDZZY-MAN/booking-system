package cn.shopbooking.booking;
import java.sql.DriverManager;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;
@EnabledIfEnvironmentVariable(named="SEAT_TEST_DB_URL",matches=".+")
class MerchantMigrationTest {
 @Test void preservesLegacyBookingsAndUsesWaitingForNewBookings()throws Exception{
  String schema="merchant_upgrade_"+UUID.randomUUID().toString().replace("-","");String url=System.getenv("SEAT_TEST_DB_URL"),user=System.getenv().getOrDefault("SEAT_TEST_DB_USER","shopbooking"),pass=System.getenv().getOrDefault("SEAT_TEST_DB_PASSWORD","");String scoped=url+(url.contains("?")?"&":"?")+"currentSchema="+schema+",public";
  try(var c=DriverManager.getConnection(url,user,pass);var s=c.createStatement()){s.execute("create schema "+schema);}
  try{
   Flyway.configure().dataSource(scoped,user,pass).defaultSchema(schema).target("17").load().migrate();
   try(var c=DriverManager.getConnection(scoped,user,pass);var s=c.createStatement()){
    s.execute("insert into shop(name,slug) values('Legacy shop','legacy-shop')");s.execute("insert into employee(shop_id,name,active) values(1,'Employee',true)");s.execute("insert into service(shop_id,name,duration_minutes,active) values(1,'Legacy service',30,true)");
    s.execute("insert into booking(id,shop_id,employee_id,service_id,service_name,employee_name,starts_at,ends_at,customer_name,contact,status,request_key) values(gen_random_uuid(),1,1,1,'Legacy service','Employee','2030-06-03T09:00:00+08:00','2030-06-03T09:30:00+08:00','Customer','Contact','CONFIRMED',gen_random_uuid())");
   }
   Flyway.configure().dataSource(scoped,user,pass).defaultSchema(schema).load().migrate();
   try(var c=DriverManager.getConnection(scoped,user,pass);var s=c.createStatement()){
    try(var rs=s.executeQuery("select service_state,actual_started_at,extract(epoch from ends_at-starts_at)::int from booking")){assertTrue(rs.next());assertEquals("LEGACY",rs.getString(1));assertNull(rs.getObject(2));assertEquals(1800,rs.getInt(3));}
    s.execute("insert into booking(id,shop_id,employee_id,service_id,service_name,employee_name,starts_at,ends_at,customer_name,contact,status,request_key) values(gen_random_uuid(),1,1,1,'New service','Employee','2030-06-03T10:00:00+08:00','2030-06-03T10:30:00+08:00','Customer','Contact','CONFIRMED',gen_random_uuid())");
    try(var rs=s.executeQuery("select count(*) from booking where service_state='WAITING'")){assertTrue(rs.next());assertEquals(1,rs.getInt(1));}
   }
  }finally{try(var c=DriverManager.getConnection(url,user,pass);var s=c.createStatement()){s.execute("drop schema "+schema+" cascade");}}
 }
}
