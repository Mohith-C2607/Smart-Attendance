package com.attendance.service;

import com.attendance.config.AppProperties;
import com.attendance.repository.ClassSessionRepository;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** NFR-PRV-05: deletes sessions (and, by cascade, attendance, audit and detections) past the retention period. */
@Component
public class RetentionJob {
    private static final Logger log = LoggerFactory.getLogger(RetentionJob.class);
    private final ClassSessionRepository sessions;
    private final AppProperties props;

    public RetentionJob(ClassSessionRepository sessions, AppProperties props) {
        this.sessions = sessions;
        this.props = props;
    }

    @Scheduled(cron = "0 30 2 * * *")
    @Transactional
    public void purge() {
        if (props.retentionYears() <= 0) return;
        var cutoff = ZonedDateTime.now(ZoneId.of(props.timeZone())).minusYears(props.retentionYears()).toInstant();
        int n = sessions.deleteOlderThan(cutoff);
        if (n > 0) log.info("Retention: deleted {} sessions older than {}", n, cutoff);
    }
}
