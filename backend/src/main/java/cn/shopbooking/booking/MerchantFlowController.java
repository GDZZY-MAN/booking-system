package cn.shopbooking.booking;

import cn.shopbooking.account.Accounts.Viewer;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class MerchantFlowController {
    private final MerchantFlow flow;
    public MerchantFlowController(MerchantFlow flow){this.flow=flow;}
    @GetMapping({"/owner/service-progress","/employee/service-progress"}) public MerchantFlow.Snapshot snapshot(@AuthenticationPrincipal Viewer v){return flow.snapshot(v);}
    @PutMapping("/owner/queue/config") public MerchantFlow.Config config(@AuthenticationPrincipal Viewer v,@RequestBody MerchantFlow.Config input){return flow.configure(v,input);}
    @PostMapping({"/owner/bookings/{id}/{action:start|finish|extend|no-show}","/employee/bookings/{id}/{action:start|finish|extend|no-show}"}) public MerchantFlow.Snapshot action(@AuthenticationPrincipal Viewer v,@PathVariable UUID id,@PathVariable String action,@RequestBody MerchantFlow.Action input){return flow.action(v,id,action,input);}
    @GetMapping({"/owner/bookings/{id}/extension-preview","/employee/bookings/{id}/extension-preview"}) public MerchantFlow.ExtensionPreview extension(@AuthenticationPrincipal Viewer v,@PathVariable UUID id,@RequestParam int minutes){return flow.extension(v,id,minutes);}
    @GetMapping("/public/{slug}/appointment-progress") public MerchantFlow.AppointmentPreview appointmentPreview(@PathVariable String slug,@RequestParam long employeeId,@RequestParam java.time.OffsetDateTime startsAt){return flow.appointmentPreview(slug,employeeId,startsAt);}
    @GetMapping("/public/{slug}/queue") public MerchantFlow.Preview preview(@PathVariable String slug,@RequestParam long serviceId,@RequestParam(required=false) Long employeeId){return flow.publicPreview(slug,serviceId,employeeId);}
    @PostMapping("/reader/queues/{slug}") public MerchantFlow.Issued take(@AuthenticationPrincipal Viewer v,@PathVariable String slug,@RequestBody MerchantFlow.Take input){return flow.take(slug,input,v.readerId(),null);}
    @PostMapping({"/owner/queue","/employee/queue"}) public MerchantFlow.Issued takeForCustomer(@AuthenticationPrincipal Viewer v,@RequestBody MerchantFlow.Take input){return flow.take(null,input,null,v);}
    @PostMapping({"/owner/queue/{id}/call","/employee/queue/{id}/call"}) public MerchantFlow.Snapshot call(@AuthenticationPrincipal Viewer v,@PathVariable UUID id){return flow.call(v,id);}
    @PostMapping({"/owner/queue/{id}/cancel","/employee/queue/{id}/cancel"}) public void cancel(@AuthenticationPrincipal Viewer v,@PathVariable UUID id){flow.cancelTicket(v,null,id,null);}
    @GetMapping("/reader/queues") public List<MerchantFlow.TicketView> mine(@AuthenticationPrincipal Viewer v){return flow.mine(v.readerId());}
    @PostMapping("/reader/queues/{id}/cancel") public void cancelMine(@AuthenticationPrincipal Viewer v,@PathVariable UUID id){flow.cancelTicket(null,v.readerId(),id,null);}
    @GetMapping("/reader/service-progress") public List<MerchantFlow.Progress> progress(@AuthenticationPrincipal Viewer v){return flow.mineProgress(v.readerId());}
    @GetMapping("/public/queue-tickets/{id}") public MerchantFlow.TicketView token(@PathVariable UUID id,@RequestParam String token){return flow.byToken(id,token);}
    @GetMapping("/reader/service-notices") public List<MerchantFlow.Notice> notices(@AuthenticationPrincipal Viewer v){return flow.notices(v.readerId());}
    @PostMapping("/reader/service-notices/{id}/seen") public void seen(@AuthenticationPrincipal Viewer v,@PathVariable long id){flow.seen(v.readerId(),id);}
}
