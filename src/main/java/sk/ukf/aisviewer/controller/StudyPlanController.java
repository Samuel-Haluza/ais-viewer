package sk.ukf.aisviewer.controller;

import sk.ukf.aisviewer.App;
import sk.ukf.aisviewer.AppLog;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import sk.ukf.aisviewer.model.*;
import sk.ukf.aisviewer.service.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

public class StudyPlanController {
    private static final Logger LOG = AppLog.get(StudyPlanController.class);

    @FXML private ComboBox<StudyDirection> primaryDirectionCombo;
    @FXML private ComboBox<StudyDirection> secondaryDirectionCombo;
    @FXML private TableView<Recommendation> mandatoryTable;
    @FXML private TableView<Recommendation> recommendationTable;
    @FXML private TableView<PlannedSubject> plannedTable;
    @FXML private Label statusLabel;
    @FXML private Label creditsLabel;
    @FXML private Button addRecommendationButton;
    @FXML private Button removePlannedButton;

    private final StudyPlanCatalogService catalogService = new StudyPlanCatalogService();
    private final UserStudyPlanService userPlanService = new UserStudyPlanService();
    private final RecommendationService recommendationService = new RecommendationService();
    private final StudyPlanCreditsService creditsService = new StudyPlanCreditsService();
    private final SubjectInfoService subjectInfoService = new SubjectInfoService();
    private UserStudyPlan plan;
    private StudyPlanCatalog catalog;
    /** Počas nastavovania smerov z kódu sa nemá spúšťať directionsChanged. */
    private boolean updatingCombos;
    private List<Subject> completedSubjects = List.of();

    @FXML
    public void initialize() {
        primaryDirectionCombo.setItems(FXCollections.observableArrayList(StudyDirection.values()));
        List<StudyDirection> secondary = new ArrayList<>();
        secondary.add(null);
        secondary.addAll(List.of(StudyDirection.values()));
        secondaryDirectionCombo.setItems(FXCollections.observableArrayList(secondary));
        secondaryDirectionCombo.setButtonCell(new ListCell<>() {
            @Override protected void updateItem(StudyDirection item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item == null ? "Bez vedľajšieho smeru" : item.toString());
            }
        });
        secondaryDirectionCombo.setCellFactory(list -> new ListCell<>() {
            @Override protected void updateItem(StudyDirection item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item == null ? "Bez vedľajšieho smeru" : item.toString());
            }
        });
        configureTables();
        addRecommendationButton.disableProperty().bind(
                recommendationTable.getSelectionModel().selectedItemProperty().isNull());
        hintWhenDisabled(addRecommendationButton, "Najprv vyber predmet v tabuľke");
        removePlannedButton.disableProperty().bind(
                plannedTable.getSelectionModel().selectedItemProperty().isNull());
        primaryDirectionCombo.setPromptText("Vyber hlavný smer");
        primaryDirectionCombo.setOnAction(event -> directionsChanged());
        secondaryDirectionCombo.setOnAction(event -> directionsChanged());
        plan = userPlanService.load();
    }

    /**
     * JavaFX neukáže tooltip na zakázanom tlačidle (nedostáva udalosti myši). Tlačidlo sa preto
     * obalí do priehľadného StackPane a nápoveda sa ukáže na obale – len kým je tlačidlo zakázané.
     */
    private static void hintWhenDisabled(Button button, String hint) {
        if (!(button.getParent() instanceof javafx.scene.layout.Pane parent)) return;
        int index = parent.getChildren().indexOf(button);
        javafx.scene.layout.StackPane wrapper = new javafx.scene.layout.StackPane();
        wrapper.setPickOnBounds(true);
        parent.getChildren().set(index, wrapper);
        wrapper.getChildren().add(button);
        Tooltip tooltip = new Tooltip(hint);
        Runnable update = () -> {
            if (button.isDisabled()) Tooltip.install(wrapper, tooltip);
            else Tooltip.uninstall(wrapper, tooltip);
        };
        button.disabledProperty().addListener((obs, was, now) -> update.run());
        update.run();
    }

    public void update(StudentInfo studentInfo, List<Subject> currentSubjects,
                       LocalCacheService.CacheSnapshot snapshot) {
        DegreeLevel level = catalogService.resolveDegreeLevel(studentInfo);
        StudyForm form = catalogService.resolveStudyForm(studentInfo);
        try {
            catalog = catalogService.load(level, form).orElse(null);
        } catch (RuntimeException e) {
            // poškodený katalóg nesmie zabrániť otvoreniu hlavného okna
            LOG.log(Level.WARNING, "Katalóg študijného plánu sa nepodarilo načítať.", e);
            catalog = null;
        }
        LOG.fine("degreeLevel=" + level + ", studyForm=" + form
                + ", catalog=" + catalogService.resourceName(level, form)
                + ", subjects=" + (catalog == null ? 0 : catalog.getSubjects().size()));
        completedSubjects = StudyPlanCompletionService.aggregateSubjects(currentSubjects, snapshot);
        printEnrollmentDiagnostics(snapshot, completedSubjects);
        if (catalog == null) {
            statusLabel.setText("Lokálny katalóg pre " + level + " / " + form
                    + " nie je dostupný.");
            clearTables();
            return;
        }
        // výber z kódu spúšťa setOnAction – bez príznaku by sa plán pri každom update 2× uložil
        updatingCombos = true;
        try {
            primaryDirectionCombo.getSelectionModel().select(plan.getPrimaryDirection());
            secondaryDirectionCombo.getSelectionModel().select(plan.getSecondaryDirection());
        } finally {
            updatingCombos = false;
        }
        refresh();
    }

    @FXML
    private void addSelectedRecommendation() {
        addSelected(recommendationTable);
    }

    @FXML
    private void removeSelectedPlanned() {
        PlannedSubject selected = plannedTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            userPlanService.removeSubject(plan, selected.getSubjectCode());
            saveAndRefresh();
        }
    }

    private void addSelected(TableView<Recommendation> table) {
        Recommendation selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) return;
        userPlanService.addSubject(plan, selected.getSubject());
        saveAndRefresh();
    }

    @FXML
    private void showAllPvp() {
        if (catalog == null) return;
        TextField search = new TextField();
        search.setPromptText("Hľadať podľa názvu alebo kódu");
        TableView<Recommendation> table = new TableView<>();
        table.getStyleClass().add("subject-table");
        List<Recommendation> allPvp = new ArrayList<>(recommendationService.otherSubjects(
                catalog, completedSubjects, plan.getPlannedSubjects(),
                plan.getPrimaryDirection(), plan.getSecondaryDirection()));
        table.setItems(FXCollections.observableArrayList(allPvp));
        addDialogColumns(table);
        search.textProperty().addListener((observable, oldValue, newValue) -> {
            String query = newValue == null ? "" : newValue.trim().toLowerCase(Locale.ROOT);
            table.setItems(FXCollections.observableArrayList(allPvp.stream()
                    .filter(item -> query.isBlank()
                            || item.getSubject().getName().toLowerCase(Locale.ROOT).contains(query)
                            || normalize(item.getSubject().getCode()).contains(query))
                    .toList()));
        });
        Button add = new Button("Pridať do plánu");
        add.getStyleClass().add("primary-button");
        add.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        add.setOnAction(event -> {
            Recommendation selected = table.getSelectionModel().getSelectedItem();
            if (selected != null) {
                addRecommendation(selected);
                table.getItems().remove(selected);
            }
        });
        search.setAccessibleText("Hľadať predmet");
        VBox.setVgrow(table, javafx.scene.layout.Priority.ALWAYS);
        VBox content = new VBox(8, search, table, add);
        content.setPadding(new javafx.geometry.Insets(16, 16, 0, 16));
        // dialóg na monitore hlavného okna a veľkosť podľa neho (nie podľa hlavnej obrazovky)
        javafx.stage.Window owner = App.activeWindow();
        double screenHeight = App.screenBounds(owner).getHeight();
        content.setPrefSize(760, Math.max(280, Math.min(480, screenHeight - 160)));
        Dialog<Void> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("Všetky povinne voliteľné predmety");
        ThemeManager.getInstance().applyTheme(dialog.getDialogPane());
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().add(
                new ButtonType("Zavrieť", ButtonBar.ButtonData.CANCEL_CLOSE));
        dialog.showAndWait();
    }

    private void addRecommendation(Recommendation recommendation) {
        userPlanService.addSubject(plan, recommendation.getSubject());
        saveAndRefresh();
    }

    private void directionsChanged() {
        if (plan == null || updatingCombos) return;
        try {
            userPlanService.setDirections(plan, primaryDirectionCombo.getValue(),
                    secondaryDirectionCombo.getValue());
            saveAndRefresh();
        } catch (IllegalArgumentException e) {
            statusLabel.setText(e.getMessage());
        }
    }

    private void saveAndRefresh() {
        try {
            userPlanService.save(plan);
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "Plán sa nepodarilo uložiť.", e);
            statusLabel.setText("Plán sa nepodarilo uložiť: " + e.getMessage());
            return;
        }
        // chyba pri prepočte nie je chyba ukladania – preto mimo try vyššie
        refresh();
    }

    private void refresh() {
        if (catalog == null) {
            // bez katalógu sa nedá nič prepočítať (smer sa dá zmeniť, plán sa uloží)
            clearTables();
            return;
        }
        List<PlannedSubject> planned = plan.getPlannedSubjects();
        List<Recommendation> mandatory = recommendationService.mandatory(catalog, completedSubjects, planned);
        mandatoryTable.setItems(FXCollections.observableArrayList(mandatory));
        List<Recommendation> recommendations = recommendationService.recommendations(
                catalog, completedSubjects, planned, plan.getPrimaryDirection(),
                plan.getSecondaryDirection());
        recommendationTable.setItems(FXCollections.observableArrayList(
                recommendations));
        plannedTable.setItems(FXCollections.observableArrayList(planned));
        int plannedCredits = creditsService.plannedCredits(catalog, plan, completedSubjects);
        int acquired = creditsService.acquiredTotalCredits(completedSubjects);
        int required = catalog.getRequiredTotalCredits();
        creditsLabel.setText("Získané " + acquired + " z " + required + " kr.    Naplánované "
                + plannedCredits + " kr.    Po splnení plánu " + (acquired + plannedCredits)
                + " z " + required + " kr.");
        statusLabel.setText("");
    }

    private void configureTables() {
        addMandatoryColumns();
        addRecommendationColumns();
        TableColumn<PlannedSubject, String> subject = TableUi.textColumn("Predmet",
                planned -> catalogService.findByCode(catalog, planned.getSubjectCode())
                        .map(CurriculumSubject::getName)
                        .orElse("Neznámy predmet"));
        TableColumn<PlannedSubject, String> code = TableUi.textColumn("Kód", PlannedSubject::getSubjectCode);
        TableColumn<PlannedSubject, String> credits = TableUi.textColumn("Kr.",
                planned -> catalogService.findByCode(catalog, planned.getSubjectCode())
                        .map(subjectItem -> String.valueOf(subjectItem.getCredits()))
                        .orElse("0"));
        TableUi.numeric(credits);
        TableUi.code(code);
        TableColumn<PlannedSubject, String> year = TableUi.textColumn("Ročník",
                planned -> String.valueOf(planned.getPlannedYear()));
        TableColumn<PlannedSubject, String> semester = TableUi.textColumn("Semester",
                planned -> semesterText(planned.getPlannedSemester()));
        TableColumn<PlannedSubject, Void> info = infoColumn(planned -> catalog == null ? Optional.empty()
                : catalogService.findByCode(catalog, planned.getSubjectCode()));
        plannedTable.getColumns().setAll(subject, code, credits, year, semester, info);
        // Predmet | Kr. | Kedy | Detail   …   podiely zo šírky tabuľky
        TableUi.columnWeights(mandatoryTable, 0.50, 0.10, 0.32, 0.08);
        TableUi.columnWeights(recommendationTable, 0.40, 0.08, 0.22, 0.22, 0.08);
        TableUi.columnWeights(plannedTable, 0.38, 0.14, 0.10, 0.12, 0.18, 0.08);
        for (TableView<?> table : List.of(mandatoryTable, recommendationTable, plannedTable)) {
            TableUi.fitHeightToRows(table);
        }
        statusLabel.managedProperty().bind(statusLabel.textProperty().isNotEmpty());
        mandatoryTable.setRowFactory(table -> recommendationRow());
        recommendationTable.setRowFactory(table -> recommendationRow());
        plannedTable.setRowFactory(table -> {
            TableRow<PlannedSubject> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    catalogService.findByCode(catalog, row.getItem().getSubjectCode())
                            .ifPresent(this::openSubjectInfo);
                }
            });
            return row;
        });
    }

    /** Dvojklik na riadok otvorí detail predmetu (rovnako ako tlačidlo ⓘ). */
    private TableRow<Recommendation> recommendationRow() {
        TableRow<Recommendation> row = new TableRow<>();
        row.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2 && !row.isEmpty()) {
                openSubjectInfo(row.getItem().getSubject());
            }
        });
        return row;
    }


    private void addMandatoryColumns() {
        mandatoryTable.getColumns().setAll(nameColumn(), creditsColumn(), semesterColumn(),
                recommendationInfoColumn());
    }

    private void addRecommendationColumns() {
        TableColumn<Recommendation, String> subject = TableUi.textColumn("Predmet",
                item -> item.getSubject().getName() + " (" + item.getSubject().getCode() + ")");
        TableColumn<Recommendation, String> reason = TableUi.textColumn("Prečo odporúčame",
                item -> reasonText(item.getReason()));
        recommendationTable.getColumns().setAll(subject, creditsColumn(), semesterColumn(), reason,
                recommendationInfoColumn());
    }

    private TableColumn<Recommendation, String> nameColumn() {
        return TableUi.textColumn("Predmet", item -> item.getSubject().getName());
    }

    private TableColumn<Recommendation, String> creditsColumn() {
        TableColumn<Recommendation, String> credits = TableUi.textColumn("Kr.",
                item -> String.valueOf(item.getSubject().getCredits()));
        TableUi.numeric(credits);
        return credits;
    }

    private TableColumn<Recommendation, String> semesterColumn() {
        return TableUi.textColumn("Kedy", item -> yearText(item.getSubject().getRecommendedYear()) + ", "
                + semesterText(item.getSubject().getSemester()));
    }

    private void addDialogColumns(TableView<Recommendation> table) {
        TableColumn<Recommendation, String> code = TableUi.textColumn("Kód", item -> item.getSubject().getCode());
        TableUi.code(code);
        table.getColumns().setAll(nameColumn(), code, creditsColumn(), semesterColumn(),
                recommendationInfoColumn());
        TableUi.columnWeights(table, 0.42, 0.16, 0.07, 0.24, 0.11);
    }

    /** Ročník 0 v katalógu = záverečná práca / štátnice (nemá pevný ročník). */
    static String yearText(int year) {
        return year > 0 ? year + ". ročník" : "Záver štúdia";
    }

    private TableColumn<Recommendation, Void> recommendationInfoColumn() {
        return infoColumn(item -> Optional.ofNullable(item.getSubject()));
    }

    /** Stĺpec s tlačidlom Detail; {@code subjectOf} povie, ktorý predmet z katalógu riadok zobrazuje. */
    private <T> TableColumn<T, Void> infoColumn(Function<T, Optional<CurriculumSubject>> subjectOf) {
        TableColumn<T, Void> column = new TableColumn<>("");
        column.setCellFactory(table -> new TableCell<>() {
            private final Button button = new Button("Detail");
            {
                button.getStyleClass().add("table-info-button");
                button.setTooltip(new Tooltip("Informačný list predmetu (alebo dvojklik na riadok)"));
                button.setOnAction(event -> {
                    // riadok namiesto getIndex() – index môže byť po zmene zoznamu mimo rozsahu
                    T item = getTableRow() == null ? null : getTableRow().getItem();
                    if (item != null) subjectOf.apply(item).ifPresent(StudyPlanController.this::openSubjectInfo);
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : button);
            }
        });
        return column;
    }

    private void openSubjectInfo(CurriculumSubject subject) {
        SubjectInfoDialog.show(subject, catalog, subjectInfoService);
    }

    private String semesterText(Semester semester) {
        String text = SubjectInfoDialog.semesterText(semester);
        return text == null ? "—" : text; // plán alebo katalóg bez semestra nesmie zhodiť tabuľku
    }

    private String normalize(String code) {
        return code == null ? "" : code.trim().toLowerCase(Locale.ROOT);
    }

    private String reasonText(RecommendationReason reason) {
        if (reason == RecommendationReason.PRIMARY_DIRECTION && plan != null
                && plan.getPrimaryDirection() != null) {
            return "Odporúčaný pre hlavný smer "
                    + plan.getPrimaryDirection().getSlovakName();
        }
        if (reason == RecommendationReason.SECONDARY_DIRECTION && plan != null
                && plan.getSecondaryDirection() != null) {
            return "Odporúčaný pre vedľajší smer "
                    + plan.getSecondaryDirection().getSlovakName();
        }
        return reason.getDisplayName();
    }

    private void printEnrollmentDiagnostics(LocalCacheService.CacheSnapshot snapshot,
                                            List<Subject> aggregated) {
        if (!LOG.isLoggable(Level.FINE)) return; // diagnostika len s -Dais.debug=true
        if (snapshot == null || snapshot.getEnrollmentData() == null) return;
        snapshot.getEnrollmentData().forEach((year, data) -> {
            long completed = data.getSubjects().stream()
                    .filter(SubjectCompletionService::isCompleted).count();
            LOG.fine("enrollment=" + year + ", subjects="
                    + data.getSubjects().size() + ", completed=" + completed);
        });
        LOG.fine("completed catalog codes="
                + CompletedSubjectsService.completedCodes(catalog, aggregated));
    }

    private void clearTables() {
        mandatoryTable.getItems().clear();
        recommendationTable.getItems().clear();
        plannedTable.getItems().clear();
        creditsLabel.setText("");
    }
}
