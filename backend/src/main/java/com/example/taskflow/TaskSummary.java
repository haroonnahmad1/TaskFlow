package com.example.taskflow;

public class TaskSummary {

    private int total;
    private int todo;
    private int inProgress;
    private int done;
    private double averagePriority;

    public TaskSummary() {
    }

    public int getTotal() {
        return total;
    }

    public int getTodo() {
        return todo;
    }

    public int getInProgress() {
        return inProgress;
    }

    public int getDone() {
        return done;
    }

    public double getAveragePriority() {
        return averagePriority;
    }

    public void setTotal(int total) {
        this.total = total;
    }

    public void setTodo(int todo) {
        this.todo = todo;
    }

    public void setInProgress(int inProgress) {
        this.inProgress = inProgress;
    }

    public void setDone(int done) {
        this.done = done;
    }

    public void setAveragePriority(double averagePriority) {
        this.averagePriority = averagePriority;
    }
}