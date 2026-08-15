package com.fitness.exercise.internal.seed;

import java.util.List;

public final class ExerciseSeedImportException extends RuntimeException {

    private final List<SeedImportProblem> problems;

    ExerciseSeedImportException(List<SeedImportProblem> problems) {
        super(format(problems));
        this.problems = List.copyOf(problems);
    }

    ExerciseSeedImportException(SeedImportProblem problem, Throwable cause) {
        super(format(List.of(problem)), cause);
        this.problems = List.of(problem);
    }

    public List<SeedImportProblem> problems() {
        return problems;
    }

    private static String format(List<SeedImportProblem> problems) {
        var report = new StringBuilder("Exercise seed import rejected ")
                .append(problems.size())
                .append(" problem(s):");
        for (SeedImportProblem problem : problems) {
            report.append(System.lineSeparator())
                    .append("row ").append(problem.rowNumber())
                    .append(problem.externalId() == null ? "" : " [" + problem.externalId() + "]")
                    .append(" ").append(problem.field())
                    .append(problem.rejectedValue() == null ? "" : "='" + problem.rejectedValue() + "'")
                    .append(": ").append(problem.message());
        }
        return report.toString();
    }
}
