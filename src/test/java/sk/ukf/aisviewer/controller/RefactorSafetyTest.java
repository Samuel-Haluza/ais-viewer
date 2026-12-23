package sk.ukf.aisviewer.controller;

import org.junit.jupiter.api.Test;
import sk.ukf.aisviewer.model.Semester;
import sk.ukf.aisviewer.model.Subject;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Zachytáva správanie, ktoré pri zjednotení duplicitného kódu nesmie zmeniť. */
class RefactorSafetyTest {

    private static Subject subject(String credits, String grade) {
        return new Subject("Predmet " + grade, "P" + grade, credits, "ZS", "S", grade, "", "Povinné predmety");
    }

    @Test
    void weightedAverageOnCreditsTab() {
        assertEquals("-", CreditsController.calculateWeightedAverage(null));
        assertEquals("-", CreditsController.calculateWeightedAverage(List.of()));
        // nesplnený predmet (FX, bez známky) sa nezaráta
        assertEquals("-", CreditsController.calculateWeightedAverage(List.of(subject("6 K", "FX - nedostatočne (4)"),
                subject("6 K", "-"))));
        // (1 * 6 + 2 * 3) / 9 = 1,33; ABS a predmet bez kreditov sa do priemeru nerátajú
        assertEquals("1,33", CreditsController.calculateWeightedAverage(List.of(
                subject("6 K", "A - výborne (1)"),
                subject("3 K", "C - dobre (2)"),
                subject("3 K", "ABS - absolvoval/a"),
                subject("-", "B - veľmi dobre (1,5)"))));
    }

    @Test
    void semesterNames() {
        assertEquals("zimný", SubjectInfoDialog.semesterText(Semester.WINTER));
        assertEquals("letný", SubjectInfoDialog.semesterText(Semester.SUMMER));
        assertEquals("zimný alebo letný", SubjectInfoDialog.semesterText(Semester.BOTH));
        assertNull(SubjectInfoDialog.semesterText(null));
    }
}
