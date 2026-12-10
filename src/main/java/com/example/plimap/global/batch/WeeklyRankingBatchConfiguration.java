package com.example.plimap.global.batch;

import com.example.plimap.domain.home.entity.RankingExcludedTrack;
import com.example.plimap.domain.home.entity.WeeklyTrackRankingItem;
import com.example.plimap.domain.home.entity.WeeklyTrackRankingSnapshot;
import com.example.plimap.domain.home.repository.WeeklyTrackRankingSnapshotRepository;
import com.example.plimap.domain.home.repository.lock.WeeklyTrackRankingLockRepository;
import com.example.plimap.domain.home.repository.query.impl.WeeklyTrackRankingQueryRepositoryImpl;
import com.example.plimap.domain.home.service.command.impl.WeeklyTrackRankingCommandServiceImpl;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.global.config.JpaAuditingConfig;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;

// Explicit source only; not component-scanned by the API.
@ImportAutoConfiguration({DataSourceAutoConfiguration.class, HibernateJpaAutoConfiguration.class,
        TransactionAutoConfiguration.class})
@EnableJpaRepositories(basePackageClasses = WeeklyTrackRankingSnapshotRepository.class)
@Import({JpaAuditingConfig.class, WeeklyTrackRankingCommandServiceImpl.class,
        WeeklyTrackRankingLockRepository.class, WeeklyTrackRankingQueryRepositoryImpl.class})
public class WeeklyRankingBatchConfiguration {
    @Bean
    static PersistenceManagedTypes rankingManagedTypes() {
        return PersistenceManagedTypes.of(WeeklyTrackRankingSnapshot.class.getName(),
                WeeklyTrackRankingItem.class.getName(), Track.class.getName(),
                RankingExcludedTrack.class.getName());
    }
}
