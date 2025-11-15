package com.example.taskflow;

import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class TaskService {

    private final TaskRepository repository;

    public TaskService(TaskRepository repository) {
        this.repository = repository;
    }

    public List<Task> getAll() {
        return repository.findAll();
    }

    public Task add(Task input) {
        Task task = new Task();
        task.setTitle(input.getTitle());
        task.setDescription(input.getDescription());
        task.setDueDate(input.getDueDate());
        task.setDifficulty(input.getDifficulty());

        if (input.getStatus() == null || input.getStatus().isEmpty()) {
            task.setStatus("todo");
        } else {
            task.setStatus(input.getStatus());
        }

        int score = calculatePriorityScore(task);
        task.setPriorityScore(score);

        return repository.save(task);
    }

    public Task updateStatus(int id, String newStatus) {
        return repository.findById(id)
                .map(task -> {
                    task.setStatus(newStatus);
                    int score = calculatePriorityScore(task);
                    task.setPriorityScore(score);
                    return repository.save(task);
                })
                .orElse(null);
    }

    public TaskSummary buildSummary() {
        List<Task> tasks = repository.findAll();
        int total = tasks.size();
        int todo = 0;
        int inProgress = 0;
        int done = 0;
        int scoreSum = 0;

        for (Task t : tasks) {
            String status = t.getStatus();
            if ("todo".equals(status)) {
                todo++;
            } else if ("in_progress".equals(status)) {
                inProgress++;
            } else if ("done".equals(status)) {
                done++;
            }
            scoreSum += t.getPriorityScore();
        }

        double avgScore = 0.0;
        if (total > 0) {
            avgScore = (double) scoreSum / total;
        }

        TaskSummary summary = new TaskSummary();
        summary.setTotal(total);
        summary.setTodo(todo);
        summary.setInProgress(inProgress);
        summary.setDone(done);
        summary.setAveragePriority(avgScore);

        return summary;
    }

    public String buildSuggestion() {
        List<Task> tasks = repository.findAll();
        if (tasks.isEmpty()) {
            return "No tasks yet. Add a task with a due date to get a suggestion.";
        }

        Task top = null;
        for (Task t : tasks) {
            if ("done".equals(t.getStatus())) {
                continue;
            }
            if (top == null || t.getPriorityScore() > top.getPriorityScore()) {
                top = t;
            }
        }

        if (top == null) {
            return "Nice work. All tasks are done.";
        }

        StringBuilder text = new StringBuilder();
        text.append("You should probably work on \"")
                .append(top.getTitle())
                .append("\" next. ");

        if (top.getDueDate() != null && !top.getDueDate().isEmpty()) {
            text.append("It is due on ").append(top.getDueDate()).append(". ");
        }

        if ("high".equals(top.getDifficulty())) {
            text.append("It is marked as high difficulty, so it may take more time. ");
        }

        text.append("Its priority score is ").append(top.getPriorityScore()).append(".");

        return text.toString();
    }

    private int calculatePriorityScore(Task task) {
        if (task.getStatus() != null && task.getStatus().equals("done")) {
            return 0;
        }

        int score = 50;

        long daysUntilDue = 30;
        try {
            if (task.getDueDate() != null && !task.getDueDate().isEmpty()) {
                LocalDate today = LocalDate.now();
                LocalDate due = LocalDate.parse(task.getDueDate());
                daysUntilDue = ChronoUnit.DAYS.between(today, due);
            }
        } catch (Exception e) {
            daysUntilDue = 30;
        }

        if (daysUntilDue <= 1) {
            score += 40;
        } else if (daysUntilDue <= 3) {
            score += 25;
        } else {
            score += 10;
        }

        String diff = task.getDifficulty();
        if (diff != null) {
            if (diff.equals("medium")) {
                score += 5;
            } else if (diff.equals("high")) {
                score += 15;
            }
        }

        if (score < 0) score = 0;
        if (score > 100) score = 100;
        return score;
    }
}