package sk.ukf.aisviewer.service;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import sk.ukf.aisviewer.model.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import sk.ukf.aisviewer.AppLog;

public class UserStudyPlanService {
    private static final Logger LOG = AppLog.get(UserStudyPlanService.class);
    private final Gson gson = AppJson.PRETTY;
    private final Path planFile;

    public UserStudyPlanService() {
        this(AppStorage.file("study-plan.json"));
    }

    public UserStudyPlanService(Path planFile) {
        this.planFile = Objects.requireNonNull(planFile, "planFile");
    }

    public UserStudyPlan load() {
        if (!Files.isRegularFile(planFile)) return new UserStudyPlan();
        try {
            UserStudyPlan plan = gson.fromJson(
                    Files.readString(planFile, StandardCharsets.UTF_8), UserStudyPlan.class);
            if (plan == null) return new UserStudyPlan();
            // Gson obchádza setter – null zoznam a položky bez kódu by neskôr spôsobili NPE
            plan.setPlannedSubjects(plan.getPlannedSubjects());
            plan.getPlannedSubjects().removeIf(item -> item == null || item.getSubjectCode() == null);
            return plan;
        } catch (IOException | JsonSyntaxException e) {
            // poškodený súbor nesmie zhodiť záložku; odloží sa bokom, aby ho ďalšie uloženie neprepísalo
            LOG.log(Level.WARNING, "Používateľský plán sa nepodarilo načítať, začínam s prázdnym.", e);
            backupBrokenFile();
            return new UserStudyPlan();
        }
    }

    private void backupBrokenFile() {
        try {
            Files.move(planFile, planFile.resolveSibling(planFile.getFileName() + ".poskodeny"),
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Poškodený plán sa nepodarilo odložiť.", e);
        }
    }

    private static boolean sameCode(String left, String right) {
        return left != null && left.equalsIgnoreCase(right);
    }

    public void save(UserStudyPlan plan) throws IOException {
        Objects.requireNonNull(plan, "plan");
        validateDirections(plan.getPrimaryDirection(), plan.getSecondaryDirection());
        AppStorage.writeAtomically(planFile, gson.toJson(plan));
    }

    public void validateDirections(StudyDirection primary, StudyDirection secondary) {
        if (primary != null && primary == secondary) {
            throw new IllegalArgumentException("Hlavný a vedľajší smer nesmú byť rovnaké.");
        }
    }

    public void setDirections(UserStudyPlan plan, StudyDirection primary,
                              StudyDirection secondary) {
        validateDirections(primary, secondary);
        plan.setPrimaryDirection(primary);
        plan.setSecondaryDirection(secondary);
    }

    public void addSubject(UserStudyPlan plan, String code, int year, Semester semester) {
        if (plan.getPlannedSubjects().stream()
                .anyMatch(item -> sameCode(item.getSubjectCode(), code))) {
            return;
        }
        plan.getPlannedSubjects().add(new PlannedSubject(code, year, semester));
    }

    public void addSubject(UserStudyPlan plan, CurriculumSubject subject) {
        Objects.requireNonNull(subject, "subject");
        addSubject(plan, subject.getCode(), subject.getRecommendedYear(),
                subject.getSemester() == Semester.SUMMER ? Semester.SUMMER : Semester.WINTER);
    }

    public void removeSubject(UserStudyPlan plan, String code) {
        plan.getPlannedSubjects().removeIf(item -> sameCode(item.getSubjectCode(), code));
    }
}
