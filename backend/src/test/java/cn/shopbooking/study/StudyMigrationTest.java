package cn.shopbooking.study;

import java.sql.DriverManager;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="SEAT_TEST_DB_URL",matches=".+")
class StudyMigrationTest {
    @Test void preservesLegacyWeekCoursesAndGroupWhenUpgrading() throws Exception {
        String schema="study_upgrade_"+UUID.randomUUID().toString().replace("-","");
        String url=System.getenv("SEAT_TEST_DB_URL"),user=System.getenv().getOrDefault("SEAT_TEST_DB_USER","shopbooking"),password=System.getenv().getOrDefault("SEAT_TEST_DB_PASSWORD","");
        String scoped=url+(url.contains("?")?"&":"?")+"currentSchema="+schema+",public";
        try(var c=DriverManager.getConnection(url,user,password);var s=c.createStatement()){s.execute("create schema "+schema);}
        try {
            Flyway.configure().dataSource(scoped,user,password).defaultSchema(schema).target("16").load().migrate();
            try(var c=DriverManager.getConnection(scoped,user,password);var s=c.createStatement()) {
                s.execute("insert into reader_account(username,password_hash) values('upgrade-study','test')");
                s.execute("insert into study_profile(reader_id,public_id,week_start,day_start,day_end) values(1,gen_random_uuid(),'2030-06-03',540,1260)");
                s.execute("insert into study_busy(reader_id,weekday,start_minute,end_minute,kind,label) values(1,1,600,660,'COURSE','legacy course')");
                s.execute("insert into study_group(id,owner_id,title,join_token,created_at) values(gen_random_uuid(),1,'legacy group',gen_random_uuid(),'2030-06-03T10:00:00+08:00')");
            }
            Flyway.configure().dataSource(scoped,user,password).defaultSchema(schema).load().migrate();
            try(var c=DriverManager.getConnection(scoped,user,password);var s=c.createStatement()) {
                try(var r=s.executeQuery("select week_start,day_start,day_end from study_week")){assertTrue(r.next());assertEquals("2030-06-03",r.getString(1));assertEquals(540,r.getInt(2));assertEquals(1260,r.getInt(3));assertFalse(r.next());}
                try(var r=s.executeQuery("select start_minute,end_minute,label from study_week_busy")){assertTrue(r.next());assertEquals(600,r.getInt(1));assertEquals(660,r.getInt(2));assertEquals("legacy course",r.getString(3));}
                try(var r=s.executeQuery("select title,schedule_week,activity_state from study_group")){assertTrue(r.next());assertEquals("legacy group",r.getString(1));assertEquals("2030-06-03",r.getString(2));assertEquals("DRAFT",r.getString(3));}
            }
        } finally {try(var c=DriverManager.getConnection(url,user,password);var s=c.createStatement()){s.execute("drop schema "+schema+" cascade");}}
    }
}
