import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ShiftPlanFixed {

    public static void main(String[] args) throws Exception {
        System.out.println("--- Самопроверка ShiftPlanFixed ---");

        SelfCheck selfCheck = new SelfCheck();
        ShiftPlanner planner = new ShiftPlanner();
        List<Path> tempFiles = new ArrayList<>();

        // 1. Характеризующий тест: на корректных данных состав наряда совпадает с исходной версией
        List<Brigade> validBrigades = new ArrayList<>();
        validBrigades.add(new Brigade("Иванов", 8.0, true));
        validBrigades.add(new Brigade("Петров", 6.0, true));
        validBrigades.add(new Brigade("Сидоров", 7.5, true));
        validBrigades.add(new Brigade("Козлов", 9.0, true));
        Path validFile = Files.createTempFile("shift-plan-", ".txt");
        tempFiles.add(validFile);
        String validPlan = planner.make(validBrigades, 3, validFile);
        selfCheck.check("характеризующий тест: состав наряда сохранён",
                "Иванов; Петров; Сидоров; ".equals(validPlan));
        selfCheck.check("файл наряда записан и совпадает с результатом",
                Files.readString(validFile, StandardCharsets.UTF_8).equals(validPlan));

        // 2. Фильтрация недопущенных бригад и бригад с часами больше 10 без изменения входного списка
        List<Brigade> mixedBrigades = new ArrayList<>();
        mixedBrigades.add(new Brigade("Иванов", 11.0, true));
        mixedBrigades.add(new Brigade("Петров", 0.0, true));
        mixedBrigades.add(new Brigade("Сидоров", 4.5, false));
        mixedBrigades.add(new Brigade("Козлов", 8.0, true));
        Path mixedFile = Files.createTempFile("shift-plan-", ".txt");
        tempFiles.add(mixedFile);
        String filteredPlan = planner.make(mixedBrigades, 2, mixedFile);
        selfCheck.check("фильтрация исключает часы > 10 и недопущенных",
                "Петров; Козлов; ".equals(filteredPlan));
        selfCheck.check("исходный список бригад не изменяется", mixedBrigades.size() == 4);

        // 3. Граница 10.0 включается, 10.1 исключается
        List<Brigade> boundaryBrigades = new ArrayList<>();
        boundaryBrigades.add(new Brigade("Граница", 10.0, true));
        boundaryBrigades.add(new Brigade("Сверх", 10.1, true));
        boundaryBrigades.add(new Brigade("Резерв", 5.0, true));
        Path boundaryFile = Files.createTempFile("shift-plan-", ".txt");
        tempFiles.add(boundaryFile);
        String boundaryPlan = planner.make(boundaryBrigades, 2, boundaryFile);
        selfCheck.check("граница 10.0 включается, а 10.1 исключается",
                "Граница; Резерв; ".equals(boundaryPlan));

        // 4. Журнал ведётся экземпляром планировщика и содержит записи о сформированных нарядах
        selfCheck.check("журнал планировщика содержит записи о нарядах",
                planner.getLog().size() == 3
                        && planner.getLog().get(0).endsWith("наряд сформирован"));

        // 5. Нехватка бригад приводит к осмысленному IllegalArgumentException
        selfCheck.expectIllegalArgument("нехватка бригад приводит к IllegalArgumentException", () -> {
            try {
                Path file = Files.createTempFile("shift-plan-", ".txt");
                tempFiles.add(file);
                planner.make(mixedBrigades, 3, file);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });

        // 6. Некорректные аргументы метода make отклоняются
        selfCheck.expectIllegalArgument("need <= 0 отклоняется с IllegalArgumentException", () -> {
            try {
                Path file = Files.createTempFile("shift-plan-", ".txt");
                tempFiles.add(file);
                planner.make(validBrigades, 0, file);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        selfCheck.expectIllegalArgument("null-список бригад отклоняется с IllegalArgumentException", () -> {
            try {
                Path file = Files.createTempFile("shift-plan-", ".txt");
                tempFiles.add(file);
                planner.make(null, 1, file);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });

        // 7. Некорректные данные бригады отклоняются конструктором
        selfCheck.expectIllegalArgument("пустая фамилия отклоняется с IllegalArgumentException", () ->
                new Brigade("   ", 5.0, true));
        selfCheck.expectIllegalArgument("отрицательные часы отклоняются с IllegalArgumentException", () ->
                new Brigade("Иванов", -1.0, true));

        // 8. Ошибка записи файла не проглатывается; путь детерминированно недоступен
        Path badDirectory = Files.createTempDirectory("shift-plan-bad-");
        try {
            selfCheck.expectUncheckedIo("ошибка записи файла приводит к UncheckedIOException", () -> {
                Path badPath = badDirectory.resolve("missing-subdir").resolve("наряд.txt");
                planner.make(validBrigades, 1, badPath);
            });
        } finally {
            Files.deleteIfExists(badDirectory);
        }

        for (Path tempFile : tempFiles) {
            Files.deleteIfExists(tempFile);
        }

        selfCheck.assertAllChecksPassed();
        System.out.println();
        System.out.println("Все проверки пройдены.");
    }
}

class SelfCheck {
    private int failedChecks = 0;

    void check(String checkName, boolean passed) {
        System.out.println((passed ? "[OK]   " : "[FAIL] ") + checkName);
        if (!passed) {
            failedChecks++;
        }
    }

    void expectIllegalArgument(String checkName, Runnable action) {
        boolean thrown = false;
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            thrown = true;
        }
        check(checkName, thrown);
    }

    void expectUncheckedIo(String checkName, Runnable action) {
        boolean thrown = false;
        try {
            action.run();
        } catch (UncheckedIOException expected) {
            thrown = true;
        }
        check(checkName, thrown);
    }

    void assertAllChecksPassed() {
        if (failedChecks > 0) {
            throw new AssertionError("не пройдено проверок: " + failedChecks);
        }
    }
}

class Brigade {
    private static final double MAX_SHIFT_HOURS = 10.0;

    private final String lastName;
    private final double hoursPerShift;
    private final boolean admitted;

    Brigade(String lastName, double hoursPerShift, boolean admitted) {
        if (lastName == null || lastName.isBlank()) {
            throw new IllegalArgumentException("Фамилия бригады не должна быть пустой");
        }
        if (!Double.isFinite(hoursPerShift) || hoursPerShift < 0.0) {
            throw new IllegalArgumentException("Часы смены должны быть неотрицательным конечным числом");
        }
        this.lastName = lastName.trim();
        this.hoursPerShift = hoursPerShift;
        this.admitted = admitted;
    }

    String getLastName() {
        return lastName;
    }

    double getHoursPerShift() {
        return hoursPerShift;
    }

    boolean isEligible() {
        return admitted && hoursPerShift <= MAX_SHIFT_HOURS;
    }
}

class ShiftPlanner {
    private static final String SEPARATOR = "; ";
    private static final Path DEFAULT_FILE = Path.of("наряд.txt");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final List<String> log = new ArrayList<>();

    String make(List<Brigade> brigades, int need) {
        return make(brigades, need, DEFAULT_FILE);
    }

    String make(List<Brigade> brigades, int need, Path outputFile) {
        if (brigades == null) {
            throw new IllegalArgumentException("Список бригад не должен быть null");
        }
        if (need <= 0) {
            throw new IllegalArgumentException("Количество бригад в наряде должно быть положительным");
        }
        if (outputFile == null) {
            throw new IllegalArgumentException("Путь для записи наряда не должен быть null");
        }

        List<Brigade> eligible = new ArrayList<>();
        for (Brigade brigade : brigades) {
            if (brigade == null) {
                throw new IllegalArgumentException("Список бригад не должен содержать null-элементы");
            }
            if (brigade.isEligible()) {
                eligible.add(brigade);
            }
        }

        if (eligible.size() < need) {
            throw new IllegalArgumentException(
                    "Недостаточно допущенных бригад: требуется " + need + ", доступно " + eligible.size());
        }

        StringBuilder result = new StringBuilder();
        for (int i = 0; i < need; i++) {
            result.append(eligible.get(i).getLastName()).append(SEPARATOR);
        }
        String plan = result.toString();

        try {
            Files.writeString(outputFile, plan, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Не удалось записать наряд в файл " + outputFile, e);
        }

        log.add(DATE_FORMAT.format(LocalDate.now()) + " наряд сформирован");
        return plan;
    }

    List<String> getLog() {
        return Collections.unmodifiableList(new ArrayList<>(log));
    }
}
