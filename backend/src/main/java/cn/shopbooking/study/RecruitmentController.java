package cn.shopbooking.study;

import cn.shopbooking.account.Accounts.Viewer;
import cn.shopbooking.library.SeatLifecycle;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/reader/study/recruitments")
public class RecruitmentController {
    private final StudyRecruitments recruitment; private final StudyGroups groups; private final StudyPartners study; private final SeatLifecycle lifecycle;
    public RecruitmentController(StudyRecruitments recruitment,StudyGroups groups,StudyPartners study,SeatLifecycle lifecycle) {this.recruitment=recruitment;this.groups=groups;this.study=study;this.lifecycle=lifecycle;}
    @PostMapping("/check") public StudyRecruitments.Availability check(@AuthenticationPrincipal Viewer v,@RequestBody StudyRecruitments.Check input) {return recruitment.check(v.readerId(),input);}
    @GetMapping public StudyRecruitments.Page list(@AuthenticationPrincipal Viewer v,@RequestParam(defaultValue="") String query,@RequestParam(required=false) LocalDate week,@RequestParam(defaultValue="false") boolean available,@RequestParam(defaultValue="0") int page) {lifecycle.refresh();return recruitment.list(v.readerId(),query,week==null?study.week():week,available,page);}
    @GetMapping("/{id}") public StudyRecruitments.Card detail(@AuthenticationPrincipal Viewer v,@PathVariable UUID id) {lifecycle.refresh();return recruitment.detail(v.readerId(),id);}
    @PostMapping public StudyGroups.Group publish(@AuthenticationPrincipal Viewer v,@RequestBody StudyRecruitments.Input input) {return recruitment.publish(v.readerId(),input);}
    @PutMapping("/{id}") public StudyGroups.Group update(@AuthenticationPrincipal Viewer v,@PathVariable UUID id,@RequestBody StudyRecruitments.Input input) {return recruitment.update(v.readerId(),id,input);}
    @PostMapping("/{id}/status") public StudyGroups.Group status(@AuthenticationPrincipal Viewer v,@PathVariable UUID id,@RequestBody StudyRecruitments.Status input) {return recruitment.status(v.readerId(),id,input);}
    @PostMapping("/{id}/apply") public StudyGroups.Group apply(@AuthenticationPrincipal Viewer v,@PathVariable UUID id,@RequestBody StudyGroups.Version input) {return groups.applyRecruit(v.readerId(),id,input.version());}
}
