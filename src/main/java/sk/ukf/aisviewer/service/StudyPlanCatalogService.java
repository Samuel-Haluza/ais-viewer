package sk.ukf.aisviewer.service;

import sk.ukf.aisviewer.model.*;

import java.util.List;
import java.util.Optional;
import java.util.Locale;

public class StudyPlanCatalogService {
    public Optional<StudyPlanCatalog> load(DegreeLevel degreeLevel, StudyForm studyForm) {
        String resource = resourceName(degreeLevel, studyForm);
        if (!AppJson.resourceExists(resource)) return Optional.empty();
        return Optional.ofNullable(AppJson.readResource(resource, StudyPlanCatalog.class,
                "Katalóg sa nepodarilo načítať: "));
    }

    public Optional<StudyPlanCatalog> loadForStudent(StudentInfo studentInfo) {
        DegreeLevel degreeLevel = resolveDegreeLevel(studentInfo);
        StudyForm studyForm = resolveStudyForm(studentInfo);
        return load(degreeLevel, studyForm);
    }

    public DegreeLevel resolveDegreeLevel(StudentInfo studentInfo) {
        String value = studentProgramValue(studentInfo);
        if (value.contains("ai22m") || value.contains("magister")
                || value.contains("master") || value.contains("ii. st")) {
            return DegreeLevel.MASTER;
        }
        return DegreeLevel.BACHELOR;
    }

    public StudyForm resolveStudyForm(StudentInfo studentInfo) {
        String value = studentProgramValue(studentInfo);
        return value.contains("extern") ? StudyForm.EXTERNAL : StudyForm.FULL_TIME;
    }

    private String studentProgramValue(StudentInfo studentInfo) {
        if (studentInfo == null) {
            return "";
        }
        if (studentInfo.getStudyProgram() != null && !studentInfo.getStudyProgram().isBlank()) {
            return studentInfo.getStudyProgram().toLowerCase(Locale.ROOT);
        }
        return EnrollmentName.lower(EnrollmentName.latest(studentInfo.getEnrollmentListNames()));
    }

    public String resourceName(DegreeLevel degreeLevel, StudyForm studyForm) {
        String prefix = degreeLevel == DegreeLevel.BACHELOR ? "ai22b" : "ai22m";
        String suffix = studyForm == StudyForm.FULL_TIME ? "fulltime" : "external";
        return "/study-plans/" + prefix + "-" + suffix + ".json";
    }

    public Optional<CurriculumSubject> findByCode(StudyPlanCatalog catalog, String code) {
        if (catalog == null || code == null) return Optional.empty();
        return catalog.getSubjects().stream()
                .filter(subject -> SubjectCompletionService.normalizeCode(code)
                        .equals(SubjectCompletionService.normalizeCode(subject.getCode())))
                .findFirst();
    }
}
