package cn.shopbooking.study;

import cn.shopbooking.library.Libraries;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TimeWindowsTest {
    private TimeWindows.Window w(String start,String end) {return new TimeWindows.Window(OffsetDateTime.parse("2030-06-03T"+start+":00+08:00"),OffsetDateTime.parse("2030-06-03T"+end+":00+08:00"));}
    @Test void overlappingClassesAndPrivateEventsAreSubtractedWithoutDuplicateGaps() {
        var free=TimeWindows.subtract(List.of(w("08:00","18:00")),List.of(w("09:00","11:00"),w("10:30","12:00"),w("16:00","20:00")));
        assertEquals(List.of(w("08:00","09:00"),w("12:00","16:00")),free);
    }
    @Test void commonTimeExcludesTouchingEndpointsAndAllowsExactFits() {
        assertTrue(TimeWindows.intersect(List.of(w("08:00","09:00")),List.of(w("09:00","10:00"))).isEmpty());
        assertEquals(List.of(w("10:00","11:00")),TimeWindows.intersect(List.of(w("08:00","11:00")),List.of(w("10:00","13:00"))));
        assertTrue(TimeWindows.contains(List.of(w("08:00","09:00")),w("08:00","09:00").startsAt(),w("08:00","09:00").endsAt()));
    }
    @Test void adjacentSeatsWinOverNearbyRowsAndFloorsNeverGetMixed() {
        var a=new Libraries.SeatOption(1,"A","区",false,true,true,1,1,1);
        var b=new Libraries.SeatOption(2,"B","区",false,true,true,1,2,1);
        var c=new Libraries.SeatOption(3,"C","区",false,true,true,1,1,2);
        var d=new Libraries.SeatOption(4,"D","区",false,true,true,2,1,3);
        assertEquals(List.of(1L,3L),StudyGroups.chooseSeats(List.of(a,b,c,d),2).stream().map(Libraries.SeatOption::id).toList());
        assertTrue(StudyGroups.chooseSeats(List.of(a,d),2).isEmpty());
    }
}
