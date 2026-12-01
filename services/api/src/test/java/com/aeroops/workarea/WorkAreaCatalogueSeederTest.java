package com.aeroops.workarea;

import com.aeroops.config.TestJwtDecoderConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves acceptance scenario 1: seed all 33 unique source codes once; preserve
 * {@code CLC _ LOADCONTROL}'s exact spacing; repeated import is harmless.
 *
 * {@code WorkAreaCatalogueSeeder} also runs for real as an {@code ApplicationRunner} once at
 * Spring context startup (that run commits outside any test's own transaction) — each test
 * here clears the table first, inside its own rolled-back transaction, so it genuinely
 * exercises a from-scratch seed rather than observing the startup run's already-committed
 * rows and seeing 0 newly inserted.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestJwtDecoderConfig.class)
@Transactional
class WorkAreaCatalogueSeederTest {

    @Autowired
    private WorkAreaCatalogueSeeder seeder;

    @Autowired
    private WorkAreaMasterRepository workAreaMasterRepository;

    @BeforeEach
    void clearCatalogueSeededAtContextStartup() {
        workAreaMasterRepository.deleteAll();
    }

    @Test
    void seed_insertsExactlyThirtyThreeUniqueCodes() {
        int inserted = seeder.seed();

        List<WorkAreaMaster> all = workAreaMasterRepository.findAllByOrderBySourceCodeAsc();
        assertThat(all).hasSize(33);
        assertThat(inserted).isEqualTo(33);
        assertThat(all.stream().map(WorkAreaMaster::getSourceCode).distinct()).hasSize(33);
    }

    @Test
    void seed_preservesExactSuppliedSpacingForLoadControlCode() {
        seeder.seed();

        assertThat(workAreaMasterRepository.findBySourceCode("CLC _ LOADCONTROL")).isPresent();
        assertThat(workAreaMasterRepository.findBySourceCode("CLC_LOADCONTROL")).isEmpty();
        assertThat(workAreaMasterRepository.findBySourceCode("CLC LOADCONTROL")).isEmpty();
    }

    @Test
    void seed_isIdempotent_repeatedRunInsertsNothingMoreAndNoDuplicates() {
        int firstRun = seeder.seed();
        int secondRun = seeder.seed();
        int thirdRun = seeder.seed();

        assertThat(firstRun).isEqualTo(33);
        assertThat(secondRun).isZero();
        assertThat(thirdRun).isZero();
        assertThat(workAreaMasterRepository.findAllByOrderBySourceCodeAsc()).hasSize(33);
    }

    @Test
    void seed_ekpaxsvcs_seededOnlyOnceDespiteAppearingTwiceInTheOriginalSuppliedList() {
        seeder.seed();

        long count = workAreaMasterRepository.findAllByOrderBySourceCodeAsc().stream()
                .filter(m -> "EKPAXSVCS".equals(m.getSourceCode()))
                .count();
        assertThat(count).isEqualTo(1);
    }
}
