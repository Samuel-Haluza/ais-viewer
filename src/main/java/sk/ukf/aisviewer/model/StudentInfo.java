package sk.ukf.aisviewer.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class StudentInfo {

    private String fullName;
    private String ido;
    private String studyProgram;
    private String academicYear;
    private String enrollmentListId;
    private List<String> enrollmentListIds;
    private List<String> enrollmentListNames;
    private String thesisTitle;

    public StudentInfo() {
        this.enrollmentListIds = new ArrayList<>();
        this.enrollmentListNames = new ArrayList<>();
    }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getIdo() { return ido; }
    public void setIdo(String ido) { this.ido = ido; }

    public String getStudyProgram() { return studyProgram; }
    public void setStudyProgram(String studyProgram) { this.studyProgram = studyProgram; }

    public String getAcademicYear() { return academicYear; }
    public void setAcademicYear(String academicYear) { this.academicYear = academicYear; }

    public String getEnrollmentListId() { return enrollmentListId; }
    public void setEnrollmentListId(String enrollmentListId) { this.enrollmentListId = enrollmentListId; }

    public List<String> getEnrollmentListIds() { return enrollmentListIds; }
    public void setEnrollmentListIds(List<String> enrollmentListIds) { this.enrollmentListIds = enrollmentListIds; }

    public List<String> getEnrollmentListNames() { return enrollmentListNames; }
    public void setEnrollmentListNames(List<String> enrollmentListNames) { this.enrollmentListNames = enrollmentListNames; }

    public String getThesisTitle() { return thesisTitle; }
    public void setThesisTitle(String thesisTitle) { this.thesisTitle = thesisTitle; }

    /**
     * Poradie zápisného listu v zozname názvov, alebo -1, ak názov nepoznáme
     * (id nie je v zozname, alebo zoznamy chýbajú či sú kratšie).
     */
    public int enrollmentNameIndex(String enrollmentId) {
        if (enrollmentListIds == null || enrollmentListNames == null) return -1;
        int index = enrollmentListIds.indexOf(enrollmentId);
        return index >= 0 && index < enrollmentListNames.size() ? index : -1;
    }

    /** Názov zápisného listu (napr. „2024/2025 (1AI22b)“); ak ho nepoznáme, vráti samotné id. */
    public String enrollmentNameOrId(String enrollmentId) {
        int index = enrollmentNameIndex(enrollmentId);
        return index >= 0 ? enrollmentListNames.get(index) : enrollmentId;
    }

    /** Id zápisných listov od najstaršieho akademického roka (podľa názvu). Pôvodný zoznam sa nemení. */
    public List<String> enrollmentIdsOldestFirst() {
        List<String> ids = new ArrayList<>(enrollmentListIds);
        ids.sort(Comparator.comparingInt(id -> EnrollmentName.startYear(enrollmentNameOrId(id))));
        return ids;
    }

    @Override
    public String toString() {
        return fullName + " | " + studyProgram + " (" + academicYear + ")";
    }
}
