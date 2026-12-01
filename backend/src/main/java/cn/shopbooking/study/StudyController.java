package cn.shopbooking.study;

import cn.shopbooking.account.Accounts.Viewer;
import cn.shopbooking.library.SeatLifecycle;
import java.util.*;
import java.time.LocalDate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/reader")
public class StudyController {
    private final StudyPartners study; private final StudyGroups groups; private final SeatLifecycle lifecycle; private final TimetableOcr ocr;
    public StudyController(StudyPartners study,StudyGroups groups,SeatLifecycle lifecycle,TimetableOcr ocr) {this.study=study;this.groups=groups;this.lifecycle=lifecycle;this.ocr=ocr;}
    @GetMapping("/study/profile") public StudyPartners.Profile profile(@AuthenticationPrincipal Viewer v,@RequestParam(required=false) LocalDate week) {if(week!=null) study.requireWeek(week);return study.profile(v.readerId(),week==null?study.week():week);}
    @PutMapping("/study/profile") public StudyPartners.Profile save(@AuthenticationPrincipal Viewer v,@RequestBody StudyPartners.Profile input) {return study.save(v.readerId(),input);}
    @GetMapping("/study/candidates") public List<StudyPartners.Candidate> candidates(@AuthenticationPrincipal Viewer v) {lifecycle.refresh();return study.candidates(v.readerId());}
    public record Invitation(UUID publicId) {}
    @PostMapping("/study/invitations") public Map<String,UUID> invite(@AuthenticationPrincipal Viewer v,@RequestBody Invitation input) {lifecycle.refresh();return Map.of("chatId",study.invite(v.readerId(),input.publicId()));}
    @PostMapping("/study/recognize") public TimetableOcr.Result recognize(@RequestBody TimetableOcr.Input input) {return ocr.recognize(input);}
    @GetMapping("/groups") public List<StudyGroups.Group> mine(@AuthenticationPrincipal Viewer v) {lifecycle.refresh();return groups.mine(v.readerId());}
    public record Create(String title,UUID chatId,UUID requestKey,String goal,Integer durationMinutes,LocalDate weekStart) {}
    @PostMapping("/groups") public StudyGroups.Group create(@AuthenticationPrincipal Viewer v,@RequestBody Create input) {return groups.createConfigured(v.readerId(),input.title(),input.chatId(),input.requestKey(),input.goal(),input.durationMinutes(),input.weekStart());}
    @PostMapping("/groups/join/{token}") public StudyGroups.Group join(@AuthenticationPrincipal Viewer v,@PathVariable UUID token) {return groups.join(v.readerId(),token);}
    @GetMapping("/groups/notifications") public List<StudyGroups.Notification> notifications(@AuthenticationPrincipal Viewer v) {return groups.notifications(v.readerId());}
    @PostMapping("/groups/notifications/{id}/seen") public void seen(@AuthenticationPrincipal Viewer v,@PathVariable long id) {groups.seen(v.readerId(),id);}
    @GetMapping("/groups/{id}") public StudyGroups.Group get(@AuthenticationPrincipal Viewer v,@PathVariable UUID id) {lifecycle.refresh();return groups.get(v.readerId(),id);}
    public record Approval(UUID publicId,boolean accept) {}
    @PostMapping("/groups/{id}/request") public StudyGroups.Group request(@AuthenticationPrincipal Viewer v,@PathVariable UUID id) {return groups.request(v.readerId(),id);}
    @PostMapping("/groups/{id}/approve") public StudyGroups.Group approve(@AuthenticationPrincipal Viewer v,@PathVariable UUID id,@RequestBody Approval input) {return groups.approve(v.readerId(),id,input.publicId(),input.accept());}
    @GetMapping("/groups/{id}/plans") public List<StudyGroups.Plan> plans(@AuthenticationPrincipal Viewer v,@PathVariable UUID id) {lifecycle.refresh();return groups.plans(v.readerId(),id);}
    @PostMapping("/groups/{id}/select") public StudyGroups.Group select(@AuthenticationPrincipal Viewer v,@PathVariable UUID id,@RequestBody StudyGroups.Selection input) {lifecycle.refresh();return groups.select(v.readerId(),id,input);}
    @PostMapping("/groups/{id}/confirm") public StudyGroups.Group confirm(@AuthenticationPrincipal Viewer v,@PathVariable UUID id,@RequestBody StudyGroups.Version input) {lifecycle.refresh();return groups.confirm(v.readerId(),id,input.version());}
    @GetMapping("/study/arrangements") public List<StudyGroups.Arrangement> arrangements(@AuthenticationPrincipal Viewer v) {lifecycle.refresh();return groups.arrangements(v.readerId());}
    @PostMapping("/groups/{id}/activity/settings") public StudyGroups.Group settings(@AuthenticationPrincipal Viewer v,@PathVariable UUID id,@RequestBody StudyGroups.ActivitySettings input) {return groups.settings(v.readerId(),id,input);}
    @PostMapping("/groups/{id}/activity/propose") public StudyGroups.Group proposeTime(@AuthenticationPrincipal Viewer v,@PathVariable UUID id,@RequestBody StudyGroups.TimeSelection input) {return groups.proposeTime(v.readerId(),id,input);}
    @PostMapping("/groups/{id}/activity/confirm") public StudyGroups.Group confirmTime(@AuthenticationPrincipal Viewer v,@PathVariable UUID id,@RequestBody StudyGroups.Version input) {return groups.confirmTime(v.readerId(),id,input.version());}
    @PostMapping("/groups/{id}/activity/decline") public StudyGroups.Group declineTime(@AuthenticationPrincipal Viewer v,@PathVariable UUID id,@RequestBody StudyGroups.Version input) {return groups.declineTime(v.readerId(),id,input.version());}
    @PostMapping("/groups/{id}/leave") public void leave(@AuthenticationPrincipal Viewer v,@PathVariable UUID id) {groups.leave(v.readerId(),id);}
}
