import { useEffect, useState } from 'react'

const API_BASE = 'http://localhost:8080/api/tasks'

function createEmptyTaskForm() {
  return {
    title: '',
    description: '',
    dueDate: '',
    difficulty: 'medium'
  }
}

function App() {
  const [tasks, setTasks] = useState([])
  const [summary, setSummary] = useState(null)
  const [suggestion, setSuggestion] = useState('')
  const [form, setForm] = useState(createEmptyTaskForm())
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [analyzingId, setAnalyzingId] = useState(null)

  useEffect(() => {
    refreshAll()
  }, [])

  async function refreshAll() {
    await Promise.all([loadTasks(), loadSummary()])
    await loadSuggestion(false)
  }

  async function loadTasks() {
    try {
      setError('')
      const res = await fetch(API_BASE)
      if (!res.ok) {
        throw new Error('Failed to load tasks')
      }
      const data = await res.json()
      setTasks(data)
    } catch (e) {
      console.error(e)
      setError('Could not load tasks from server.')
    }
  }

  async function loadSummary() {
    try {
      const res = await fetch(`${API_BASE}/summary`)
      if (!res.ok) {
        throw new Error('Failed to load summary')
      }
      const data = await res.json()
      setSummary(data)
    } catch (e) {
      console.error(e)
    }
  }

  async function loadSuggestion(showLoading) {
    try {
      if (showLoading) {
        setLoading(true)
      }
      const res = await fetch(`${API_BASE}/suggestion`)
      if (!res.ok) {
        throw new Error('Failed to load suggestion')
      }
      const data = await res.json()
      setSuggestion(data.message || '')
    } catch (e) {
      console.error(e)
    } finally {
      if (showLoading) {
        setLoading(false)
      }
    }
  }

  function handleFormChange(e) {
    const { name, value } = e.target
    setForm(prev => ({
      ...prev,
      [name]: value
    }))
  }

  async function handleAddTask(e) {
    e.preventDefault()
    if (!form.title.trim()) {
      alert('Title is required.')
      return
    }

    const payload = {
      title: form.title.trim(),
      description: form.description.trim(),
      dueDate: form.dueDate,
      difficulty: form.difficulty,
      status: 'todo'
    }

    try {
      setLoading(true)
      setError('')
      const res = await fetch(API_BASE, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json'
        },
        body: JSON.stringify(payload)
      })
      if (!res.ok) {
        throw new Error('Create failed')
      }
      setForm(createEmptyTaskForm())
      await loadTasks()
      await loadSummary()
      await loadSuggestion(false)
    } catch (e) {
      console.error(e)
      setError('Could not create task.')
    } finally {
      setLoading(false)
    }
  }

  async function updateStatus(id, status) {
    try {
      setLoading(true)
      setError('')
      const res = await fetch(`${API_BASE}/${id}/status`, {
        method: 'PATCH',
        headers: {
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({ status })
      })
      if (!res.ok) {
        throw new Error('Update failed')
      }
      await loadTasks()
      await loadSummary()
      await loadSuggestion(false)
    } catch (e) {
      console.error(e)
      setError('Could not update task.')
    } finally {
      setLoading(false)
    }
  }

  async function analyzeTask(id) {
    try {
      setAnalyzingId(id)
      setError('')
      const res = await fetch(`${API_BASE}/${id}/ai/analyze`, {
        method: 'POST'
      })
      if (!res.ok) {
        throw new Error('AI analyze failed')
      }
      await loadTasks()
      await loadSummary()
      await loadSuggestion(false)
    } catch (e) {
      console.error(e)
      setError('AI analysis failed for this task.')
    } finally {
      setAnalyzingId(null)
    }
  }

  const sortedTasks = [...tasks].sort((a, b) => b.priorityScore - a.priorityScore)

  return (
    <div className="page">
      <header className="header">
        <div>
          <h1>TaskFlow</h1>
          <p>Plan tasks, see priority scores, and get a small hint on what to do next.</p>
        </div>
      </header>

      <main className="main">
        <section className="panel panel-left">
          <h2>New task</h2>
          <form onSubmit={handleAddTask} className="task-form">
            <label>
              Title
              <input
                name="title"
                value={form.title}
                onChange={handleFormChange}
                placeholder="Example: Finish CS homework"
              />
            </label>

            <label>
              Description
              <textarea
                name="description"
                value={form.description}
                onChange={handleFormChange}
                placeholder="Optional notes"
              />
            </label>

            <div className="form-row">
              <label>
                Due date
                <input
                  type="date"
                  name="dueDate"
                  value={form.dueDate}
                  onChange={handleFormChange}
                />
              </label>

              <label>
                Difficulty
                <select
                  name="difficulty"
                  value={form.difficulty}
                  onChange={handleFormChange}
                >
                  <option value="low">Low</option>
                  <option value="medium">Medium</option>
                  <option value="high">High</option>
                </select>
              </label>
            </div>

            <button type="submit" className="primary-button">
              {loading ? 'Saving...' : 'Add task'}
            </button>
          </form>

          {error && (
            <div className="error-box">
              {error}
            </div>
          )}

          <section className="panel suggestion-panel">
            <div className="suggestion-header">
              <h3>Suggestion (AI)</h3>
              <button
                type="button"
                className="secondary-button"
                onClick={() => loadSuggestion(true)}
              >
                Refresh
              </button>
            </div>
            <p className="suggestion-text">
              {suggestion || 'Add a task with a due date to see a suggestion here.'}
            </p>
          </section>
        </section>

        <section className="panel panel-right">
          <h2>Your tasks</h2>

          {summary && (
            <>
              <div className="summary-bar">
                <span>Total: {summary.total}</span>
                <span>To do: {summary.todo}</span>
                <span>In progress: {summary.inProgress}</span>
                <span>Done: {summary.done}</span>
                <span>
                  Avg priority:{' '}
                  {summary.averagePriority ? summary.averagePriority.toFixed(1) : '0.0'}
                </span>
              </div>

              <p className="help-text">
                Priority is a 1–100 score. It starts at 50 and goes up for harder tasks
                and closer due dates, and drops if the task is marked done. If the local
                AI isn&apos;t running, this simple formula is what keeps the order of tasks
                reasonable.
              </p>
            </>
          )}

          <ul className="task-list">
            {sortedTasks.map(task => (
              <li key={task.id} className="task-card">
                <div className="task-main">
                  <h3>{task.title}</h3>
                  {task.description && (
                    <p className="task-description">{task.description}</p>
                  )}
                  <p className="task-meta">
                    Due: {task.dueDate || 'no date'} · Difficulty: {task.difficulty}
                  </p>

                  {task.category && (
                    <p className="task-meta">
                      Category:{' '}
                      <span className="category-pill">
                        {task.category}
                      </span>
                    </p>
                  )}
                  {task.tags && (
                    <div className="tag-row">
                      {task.tags.split(',').map(tag => (
                        <span key={tag} className="tagchip">
                          {tag.trim()}
                        </span>
                      ))}
                    </div>
                  )}
                </div>
                <div className="task-side">
                  <div className="score-badge">
                    Priority {task.priorityScore}
                  </div>
                  <div className="status-row">
                    <span className={`status status-${task.status}`}>
                      {task.status}
                    </span>
                  </div>
                  <div className="task-actions">
                    <button onClick={() => updateStatus(task.id, 'todo')}>
                      To do
                    </button>
                    <button onClick={() => updateStatus(task.id, 'in_progress')}>
                      In progress
                    </button>
                    <button onClick={() => updateStatus(task.id, 'done')}>
                      Done
                    </button>
                  </div>
                  <button
                    className="ai-analyze-btn"
                    onClick={() => analyzeTask(task.id)}
                    disabled={analyzingId === task.id || loading}
                  >
                    {analyzingId === task.id ? 'Analyzing…' : 'AI Analyze'}
                  </button>
                </div>
              </li>
            ))}
          </ul>
        </section>
      </main>
    </div>
  )
}

export default App