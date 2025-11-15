package com.example.taskflow;

import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tasks")
@CrossOrigin(origins = "*")
public class TaskController {

    private final TaskRepository taskRepository;
    private final AiService aiService;

    public TaskController(TaskRepository taskRepository, AiService aiService) {
        this.taskRepository = taskRepository;
        this.aiService = aiService;
    }

    // Basic CRUD

    @GetMapping
    public List<Task> getAll() {
        return taskRepository.findAll();
    }

    @GetMapping("/{id}")
    public Task getOne(@PathVariable Integer id) {
        return taskRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Task not found: " + id));
    }

    @PostMapping
    public Task create(@RequestBody Task task) {
        if (task.getStatus() == null || task.getStatus().isBlank()) {
            task.setStatus("todo");
        }

        if (task.getPriorityScore() == 0) {
            AiService.PriorityResult pr = aiService.computePriority(task);
            AiService.CategoryResult cr = aiService.categorize(task);
            task.setPriorityScore(pr.score());
            task.setCategory(cr.category());
            task.setTags(cr.tags());
        }

        return taskRepository.save(task);
    }

    @PutMapping("/{id}")
    public Task update(@PathVariable Integer id, @RequestBody Task updated) {
        Task existing = taskRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Task not found: " + id));

        existing.setTitle(updated.getTitle());
        existing.setDescription(updated.getDescription());
        existing.setDifficulty(updated.getDifficulty());
        existing.setDueDate(updated.getDueDate());
        existing.setPriorityScore(updated.getPriorityScore());
        existing.setStatus(updated.getStatus());
        existing.setCategory(updated.getCategory());
        existing.setTags(updated.getTags());

        return taskRepository.save(existing);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Integer id) {
        taskRepository.deleteById(id);
    }

    // Patch status only (what the frontend uses for status buttons)

    public static class StatusUpdateRequest {
        private String status;

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }
    }

    @PatchMapping("/{id}/status")
    public Task updateStatus(@PathVariable Integer id, @RequestBody StatusUpdateRequest req) {
        Task task = taskRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Task not found: " + id));

        if (req.getStatus() != null && !req.getStatus().isBlank()) {
            task.setStatus(req.getStatus());
        }

        AiService.PriorityResult pr = aiService.computePriority(task);
        AiService.CategoryResult cr = aiService.categorize(task);
        task.setPriorityScore(pr.score());
        task.setCategory(cr.category());
        task.setTags(cr.tags());

        return taskRepository.save(task);
    }

    // Summary used by the top stats bar

    @GetMapping("/summary")
    public Map<String, Object> getSummary() {
        List<Task> tasks = taskRepository.findAll();

        long total = tasks.size();
        long todo = tasks.stream()
                .filter(t -> "todo".equalsIgnoreCase(nullSafe(t.getStatus())))
                .count();
        long inProgress = tasks.stream()
                .filter(t -> "in_progress".equalsIgnoreCase(nullSafe(t.getStatus()))
                        || "in progress".equalsIgnoreCase(nullSafe(t.getStatus())))
                .count();
        long done = tasks.stream()
                .filter(t -> "done".equalsIgnoreCase(nullSafe(t.getStatus())))
                .count();

        double avg = tasks.stream()
                .mapToInt(Task::getPriorityScore)
                .average()
                .orElse(0.0);

        Map<String, Object> result = new HashMap<>();
        result.put("total", total);
        result.put("todo", todo);
        result.put("inProgress", inProgress);
        result.put("done", done);
        result.put("averagePriority", avg);
        return result;
    }

    // Short “suggestion” message used by the left panel

    @GetMapping("/suggestion")
    public Map<String, String> getSuggestion() {
        List<Task> tasks = taskRepository.findAll();
        String message = aiService.buildSmartSummary(tasks);

        Map<String, String> result = new HashMap<>();
        result.put("message", message);
        return result;
    }

    // Re-run AI on a single task when the button is clicked

    @PostMapping("/{id}/ai/analyze")
    public Task analyzeTask(@PathVariable Integer id) {
        Task task = taskRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Task not found: " + id));

        AiService.PriorityResult pr = aiService.computePriority(task);
        AiService.CategoryResult cr = aiService.categorize(task);

        task.setPriorityScore(pr.score());
        task.setCategory(cr.category());
        task.setTags(cr.tags());

        return taskRepository.save(task);
    }

    // Not used in the current UI, but ready if you want a “weekly plan” view later

    @GetMapping("/weekly-plan")
    public Map<String, String> getWeeklyPlan() {
        List<Task> tasks = taskRepository.findAll();
        String plan = aiService.buildWeeklyPlan(tasks);

        Map<String, String> result = new HashMap<>();
        result.put("plan", plan);
        return result;
    }

    private String nullSafe(String s) {
        return s == null ? "" : s;
    }
}