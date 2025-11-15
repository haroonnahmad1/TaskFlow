package com.example.taskflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

@Service
public class AiService {

    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final ObjectMapper objectMapper = new ObjectMapper();

    // Local model name for Ollama
    private final String ollamaModel = System.getenv().getOrDefault("OLLAMA_MODEL", "llama3");
    private static final String OLLAMA_CHAT_URL = "http://localhost:11434/api/chat";

    // Result types returned to the controller
    public record PriorityResult(int score, String reason, String category) {
    }

    public record CategoryResult(String category, String tags) {
    }

    // Ask the model for a priority score, reason, and category
    public PriorityResult computePriority(Task task) {
        try {
            String userContent = """
                    You are a task management assistant.
                    Given this task, return ONLY valid JSON in one line, with keys:
                    - priorityScore: integer 1-100 (higher = more urgent/important)
                    - reason: short one-sentence explanation
                    - category: one of ["SCHOOL","WORK","PERSONAL","PROJECT","OTHER"]
                    - tags: comma-separated list of 2-6 lowercase tags

                    Task:
                    title: %s
                    description: %s
                    difficulty: %s
                    dueDate: %s
                    status: %s
                    """.formatted(
                    safe(task.getTitle()),
                    safe(task.getDescription()),
                    safe(task.getDifficulty()),
                    safe(task.getDueDate()),
                    safe(task.getStatus()));

            String system = "You are a precise JSON generator. Always return strictly valid JSON, no prose.";

            String raw = callOllama(system, userContent);
            JsonNode node = objectMapper.readTree(raw);

            int score = node.path("priorityScore").asInt(fallbackPriority(task));
            String reason = node.path("reason").asText("AI did not provide a reason.");
            String category = node.path("category").asText(fallbackCategory(task));

            return new PriorityResult(clamp(score, 1, 100), reason, category);
        } catch (Exception e) {
            int score = fallbackPriority(task);
            String reason = "Local AI failed, used fallback heuristic.";
            String category = fallbackCategory(task);
            return new PriorityResult(score, reason, category);
        }
    }

    // Build a short summary of all tasks
    public String buildSmartSummary(List<Task> tasks) {
        try {
            StringBuilder sb = new StringBuilder();
            for (Task t : tasks) {
                sb.append("- [")
                        .append(safe(t.getStatus()))
                        .append("] ")
                        .append(safe(t.getTitle()))
                        .append(" (difficulty=")
                        .append(safe(t.getDifficulty()))
                        .append(", due=")
                        .append(safe(t.getDueDate()))
                        .append(", priority=")
                        .append(t.getPriorityScore())
                        .append(")\n");
            }

            String userContent = """
                    You are a productivity coach.
                    The user has this list of tasks:

                    %s

                    In 3–5 sentences, give:
                    1) A quick overview of their workload.
                    2) Which 1–3 tasks they should focus on next and why.
                    Be concise, friendly, and not cringe. No markdown, just plain text.
                    """.formatted(sb.toString());

            String system = "You summarize tasks for a busy CS student at university. Be concrete and helpful.";

            return callOllama(system, userContent);
        } catch (Exception e) {
            return fallbackSummary(tasks) + " (local AI failed, showing fallback summary.)";
        }
    }

    // Ask the model for a category and tags
    public CategoryResult categorize(Task task) {
        try {
            String userContent = """
                    Categorize this task and generate tags.

                    Return ONLY JSON, with fields:
                    - category: one of ["SCHOOL","WORK","PERSONAL","PROJECT","OTHER"]
                    - tags: comma-separated lowercase tags (2–6 items)

                    Task:
                    title: %s
                    description: %s
                    difficulty: %s
                    dueDate: %s
                    """.formatted(
                    safe(task.getTitle()),
                    safe(task.getDescription()),
                    safe(task.getDifficulty()),
                    safe(task.getDueDate()));

            String system = "You classify tasks for a student. Always output valid JSON only.";

            String raw = callOllama(system, userContent);
            JsonNode node = objectMapper.readTree(raw);

            String category = node.path("category").asText(fallbackCategory(task));
            String tags = node.path("tags").asText(fallbackTags(task));

            return new CategoryResult(category, tags);
        } catch (Exception e) {
            return new CategoryResult(fallbackCategory(task), fallbackTags(task));
        }
    }

    // Ask the model to plan the week
    public String buildWeeklyPlan(List<Task> tasks) {
        try {
            if (tasks.isEmpty()) {
                return "No tasks found. Add a few tasks and regenerate the plan.";
            }

            StringBuilder sb = new StringBuilder();
            for (Task t : tasks) {
                sb.append("- ")
                        .append(safe(t.getTitle()))
                        .append(" (status=")
                        .append(safe(t.getStatus()))
                        .append(", category=")
                        .append(safe(t.getCategory()))
                        .append(", due=")
                        .append(safe(t.getDueDate()))
                        .append(", priority=")
                        .append(t.getPriorityScore())
                        .append(")\n");
            }

            String userContent = """
                    You are planning the week for a busy CS undergrad student.
                    Here is their task list:

                    %s

                    Create a realistic weekly plan for the next 7 days:
                    - Group tasks by day (e.g., Monday, Tuesday, etc.).
                    - 2–4 tasks per day max.
                    - Mix hard tasks with easy wins.
                    - Keep it plain text (no markdown / bullets are okay with simple '•' or '-').
                    """.formatted(sb.toString());

            String system = "You create simple, realistic weekly plans that don't burn people out.";

            return callOllama(system, userContent);
        } catch (Exception e) {
            return fallbackWeeklyPlan(tasks) + "\n\n(local AI failed, showing fallback plan.)";
        }
    }

    // Call Ollama chat API and return the text content
    private String callOllama(String system, String user) throws IOException, InterruptedException {
        Map<String, Object> body = new HashMap<>();
        body.put("model", ollamaModel);
        body.put("stream", false);

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", system));
        messages.add(Map.of("role", "user", "content", user));
        body.put("messages", messages);

        String jsonBody = objectMapper.writeValueAsString(body);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(OLLAMA_CHAT_URL))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            System.out.println("Ollama API error: status=" + response.statusCode());
            System.out.println("Ollama API response body: " + response.body());
            throw new IOException("Ollama API error: " + response.statusCode());
        }

        JsonNode root = objectMapper.readTree(response.body());
        String content = root.path("message").path("content").asText(null);
        if (content == null) {
            System.out.println("Ollama unexpected response: " + response.body());
            throw new IOException("Unexpected Ollama response format");
        }
        return content;
    }

    // Helpers and fallback logic

    private String safe(String s) {
        return s == null ? "" : s;
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private Integer daysUntil(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            return null;
        }
        try {
            LocalDate target = LocalDate.parse(dateStr.trim());
            LocalDate today = LocalDate.now();
            return (int) (target.toEpochDay() - today.toEpochDay());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private int fallbackPriority(Task task) {
        int score = 50;
        String diff = safe(task.getDifficulty()).toLowerCase();

        if (diff.contains("hard") || diff.contains("high")) {
            score += 25;
        } else if (diff.contains("medium")) {
            score += 10;
        }

        Integer days = daysUntil(task.getDueDate());
        if (days != null) {
            if (days <= 0) {
                score += 30;
            } else if (days <= 2) {
                score += 20;
            } else if (days <= 7) {
                score += 10;
            }
        }

        if ("done".equalsIgnoreCase(safe(task.getStatus()))) {
            score -= 40;
        }

        return clamp(score, 1, 100);
    }

    private String fallbackCategory(Task task) {
        String text = (safe(task.getTitle()) + " " + safe(task.getDescription())).toLowerCase(Locale.ROOT);

        if (containsAny(text, "exam", "quiz", "homework", "assignment", "lecture", "class")) {
            return "SCHOOL";
        }
        if (containsAny(text, "internship", "job", "resume", "cover letter", "office", "client")) {
            return "WORK";
        }
        if (containsAny(text, "project", "app", "code", "github")) {
            return "PROJECT";
        }
        if (containsAny(text, "gym", "health", "doctor", "family", "friends", "call")) {
            return "PERSONAL";
        }
        return "OTHER";
    }

    private String fallbackTags(Task task) {
        List<String> tags = new ArrayList<>();
        tags.add("general");

        String diff = safe(task.getDifficulty()).toLowerCase();
        if (diff.contains("hard") || diff.contains("high")) {
            tags.add("hard");
        } else if (diff.contains("medium")) {
            tags.add("medium");
        } else if (diff.contains("easy") || diff.contains("low")) {
            tags.add("easy");
        }

        Integer days = daysUntil(task.getDueDate());
        if (days != null) {
            if (days <= 0) {
                tags.add("overdue");
            } else if (days <= 2) {
                tags.add("urgent");
            } else if (days <= 7) {
                tags.add("this-week");
            }
        }

        LinkedHashSet<String> set = new LinkedHashSet<>(tags);
        return String.join(",", set);
    }

    private String fallbackSummary(List<Task> tasks) {
        int total = tasks.size();
        long done = tasks.stream()
                .filter(t -> {
                    String status = safe(t.getStatus());
                    return "done".equalsIgnoreCase(status);
                })
                .count();
        long open = total - done;

        Optional<Task> top = tasks.stream()
                .sorted(Comparator.comparingInt(Task::getPriorityScore).reversed())
                .findFirst();

        StringBuilder sb = new StringBuilder();
        sb.append("You have ")
                .append(total)
                .append(" tasks: ")
                .append(open)
                .append(" open, ")
                .append(done)
                .append(" done. ");

        top.ifPresent(t -> sb.append("Top priority: \"")
                .append(safe(t.getTitle()))
                .append("\" (priority ")
                .append(t.getPriorityScore())
                .append("). "));

        sb.append("Try to finish one high-priority task and one easy win today.");
        return sb.toString();
    }

    private String fallbackWeeklyPlan(List<Task> tasks) {
        if (tasks.isEmpty()) {
            return "No tasks found. Add some tasks to get a weekly plan.";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("Fallback weekly plan (no local AI):\n");
        sb.append("- Start with the highest priority tasks early in the week.\n");
        sb.append("- Mix one hard task with one easier task each day.\n");
        sb.append("- Leave some buffer time before major due dates.\n");
        return sb.toString();
    }

    private boolean containsAny(String text, String... words) {
        for (String word : words) {
            if (text.contains(word.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }
}