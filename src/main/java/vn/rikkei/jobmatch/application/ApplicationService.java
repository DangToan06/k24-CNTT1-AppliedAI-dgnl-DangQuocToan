package vn.rikkei.jobmatch.application;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.jobmatch.common.BadRequestException;
import vn.rikkei.jobmatch.common.BusinessException;
import vn.rikkei.jobmatch.common.ResourceNotFoundException;
import vn.rikkei.jobmatch.job.Job;
import vn.rikkei.jobmatch.job.JobRepository;

@Service
@Transactional
public class ApplicationService {

    private static final Set<String> VALID_STATUSES = Set.of("SUBMITTED", "REVIEWING", "REJECTED", "HIRED");
    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = Map.of(
            "SUBMITTED", Set.of("REVIEWING", "REJECTED"),
            "REVIEWING", Set.of("REJECTED", "HIRED")
    );

    private final ApplicationRepository applicationRepository;
    private final JobRepository jobRepository;

    public ApplicationService(ApplicationRepository applicationRepository, JobRepository jobRepository) {
        this.applicationRepository = applicationRepository;
        this.jobRepository = jobRepository;
    }

    public ApplicationResponse apply(Long jobId, ApplyRequest req) {
        Job job = jobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tin tuyển dụng id=" + jobId));
        if (!"OPEN".equalsIgnoreCase(job.getStatus())) {
            throw new BusinessException(HttpStatus.CONFLICT, "JOB_CLOSED", "Tin tuyển dụng đã đóng");
        }
        String email = req.candidateEmail().trim().toLowerCase();
        if (applicationRepository.existsByJobIdAndCandidateEmailIgnoreCase(jobId, email)) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_APPLIED", "Ứng viên đã nộp hồ sơ cho tin này");
        }
        JobApplication a = new JobApplication();
        a.setJob(job);
        a.setCandidateEmail(email);
        a.setStatus("SUBMITTED");
        a.setAppliedAt(LocalDateTime.now().withNano(0));
        return ApplicationResponse.from(applicationRepository.save(a));
    }

    public ApplicationResponse updateStatus(Long id, UpdateStatusRequest req) {
        JobApplication app = applicationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ id=" + id));
        String targetStatus = req.status();
        Set<String> allowedTargets = ALLOWED_TRANSITIONS.getOrDefault(app.getStatus(), Set.of());
        if (!allowedTargets.contains(targetStatus)) {
            throw new BusinessException(HttpStatus.CONFLICT, "INVALID_TRANSITION",
                    "Không thể chuyển trạng thái từ " + app.getStatus() + " sang " + targetStatus);
        }
        app.setStatus(targetStatus);
        if ("HIRED".equals(targetStatus)) {
            Job job = app.getJob();
            job.setStatus("CLOSED");
            jobRepository.save(job);
        }
        return ApplicationResponse.from(applicationRepository.save(app));
    }

    @Transactional(readOnly = true)
    public List<ApplicationResponse> listByJob(Long jobId, String status) {
        String normalizedStatus = null;
        if (status != null && !status.isBlank()) {
            normalizedStatus = status.trim().toUpperCase(Locale.ROOT);
            if (!VALID_STATUSES.contains(normalizedStatus)) {
                throw new BadRequestException("Trạng thái hồ sơ không hợp lệ: " + status);
            }
        }
        if (!jobRepository.existsById(jobId)) {
            throw new ResourceNotFoundException("Không tìm thấy tin tuyển dụng id=" + jobId);
        }
        List<JobApplication> apps = normalizedStatus == null
                ? applicationRepository.findByJobIdOrderByAppliedAtAscIdAsc(jobId)
                : applicationRepository.findByJobIdAndStatusOrderByAppliedAtAscIdAsc(jobId, normalizedStatus);
        return apps.stream().map(ApplicationResponse::from).toList();
    }
}
