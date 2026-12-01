package com.aeroops.workarea;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Seeds the 33 unique work-area source codes from
 * docs/AEROOPS_WORKAREA_RESOURCE_ALLOCATION.md §2, exactly once per code regardless of how
 * many times this runs (acceptance scenario 1: "Seed all 33 unique source codes once;
 * preserve CLC _ LOADCONTROL; repeated import is harmless") — upsert by sourceCode, never
 * insert a duplicate. Labels/description statuses are copied verbatim from the spec table;
 * this seeder must never invent or "improve" a definition the spec itself marks unverified.
 */
@Component
public class WorkAreaCatalogueSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(WorkAreaCatalogueSeeder.class);

    /** code, display label, description status — copied verbatim from the spec's §2 table. */
    private static final List<String[]> CATALOGUE = List.of(
            new String[]{"CHKIN", "Check-in", WorkAreaMaster.STATUS_PROPOSED},
            new String[]{"CHKIN-FJ", "CHKIN-FJ", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"EKPAXSVCS", "EK passenger services", WorkAreaMaster.STATUS_PROPOSED},
            new String[]{"APTHTL", "Airport hotel", WorkAreaMaster.STATUS_PROPOSED},
            new String[]{"ASO", "ASO", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"BGSVCS", "Baggage services", WorkAreaMaster.STATUS_PROPOSED},
            new String[]{"CITY_CHKIN", "City check-in", WorkAreaMaster.STATUS_PROPOSED},
            new String[]{"CLC _ LOADCONTROL", "Load control", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"DISPATCH", "Dispatch", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"DISPCONT", "DISPCONT", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"EKAS_ULD", "EKAS ULD", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"EMACS", "EMACS", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"GATES", "Gates", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"GS", "GS", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"HCC", "HCC", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"LOUNGE", "Lounge", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"MAS", "MAS", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"OPS-ADMIN", "Operations administration", WorkAreaMaster.STATUS_PROPOSED},
            new String[]{"OPS SUPPORT", "Operations support", WorkAreaMaster.STATUS_PROPOSED},
            new String[]{"PORTER", "Porter services", WorkAreaMaster.STATUS_PROPOSED},
            new String[]{"PREMIUM", "Premium services", WorkAreaMaster.STATUS_PROPOSED},
            new String[]{"PSDM", "PSDM", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"QTU", "QTU", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"RAMP", "Ramp", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"RTC", "RTC", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"SPLSVC", "Special services", WorkAreaMaster.STATUS_PROPOSED},
            new String[]{"STPC", "STPC", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"TCC", "TCC", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"TDESK", "TDESK", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"TICKETING", "Ticketing", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"TS_DRIVERS", "TS drivers", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"TS_OPS", "TS operations", WorkAreaMaster.STATUS_UNVERIFIED},
            new String[]{"VIPSVCS", "VIP services", WorkAreaMaster.STATUS_PROPOSED}
    );

    private final WorkAreaMasterRepository workAreaMasterRepository;

    public WorkAreaCatalogueSeeder(WorkAreaMasterRepository workAreaMasterRepository) {
        this.workAreaMasterRepository = workAreaMasterRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        int result = seed();
        log.info("Work-area catalogue seed: {} code(s) inserted, {} already present (total {}).",
                result, CATALOGUE.size() - result, CATALOGUE.size());
    }

    /** @return how many of the 33 codes were newly inserted this run. */
    @Transactional
    public int seed() {
        int inserted = 0;
        for (String[] row : CATALOGUE) {
            String sourceCode = row[0];
            String displayLabel = row[1];
            String descriptionStatus = row[2];
            if (workAreaMasterRepository.findBySourceCode(sourceCode).isEmpty()) {
                workAreaMasterRepository.save(WorkAreaMaster.seed(sourceCode, displayLabel, descriptionStatus));
                inserted++;
            }
        }
        return inserted;
    }

    public static int catalogueSize() {
        return CATALOGUE.size();
    }
}
