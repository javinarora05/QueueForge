import { useEffect, useState } from 'react'
import { Activity, Database, Gauge, Layers3, RefreshCw } from 'lucide-react'
import { api } from './api.js'

function Metric({ label, value, suffix = '' }) {
  return <div className="metric-card"><span>{label}</span><strong>{value ?? '—'}{suffix}</strong></div>
}

export default function MonitoringPanel({ enabled }) {
  const [data, setData] = useState(null)
  const [queue, setQueue] = useState(null)
  const [error, setError] = useState('')
  useEffect(() => {
    if (!enabled) return
    let timer
    const load = async () => {
      if (document.hidden) { timer = window.setTimeout(load, 20000); return }
      try { const [metrics, stats] = await Promise.all([api.metrics(), api.queueStats()]); setData(metrics.data); setQueue(stats.data); setError('') }
      catch (exception) { setError(exception.response?.status === 429 ? 'Rate limited; polling paused briefly.' : 'Monitoring data unavailable.') }
      timer = window.setTimeout(load, 10000)
    }
    load()
    return () => window.clearTimeout(timer)
  }, [enabled])
  if (!enabled) return <section className="panel monitoring-panel"><div className="empty-state"><Activity size={22} /><p>Authenticate with an API key to view monitoring.</p></div></section>
  const jobs = data?.jobs
  return <section className="panel monitoring-panel"><div className="panel-heading"><div><p className="eyebrow">LIVE OPERATIONS</p><h3>System monitoring</h3></div><span className="status-pill"><span /> {error ? 'Degraded' : 'Live data'}</span></div>
    {error && <div className="notice">{error}</div>}
    <div className="metric-grid"><Metric label="Jobs submitted" value={jobs?.submitted?.toLocaleString()} /><Metric label="Completed" value={jobs?.completed?.toLocaleString()} /><Metric label="Retrying" value={jobs?.retried?.toLocaleString()} /><Metric label="DLQ" value={jobs?.dlqSize?.toLocaleString()} /><Metric label="Queue depth" value={jobs?.queueDepth?.toLocaleString()} /><Metric label="Pending webhooks" value={jobs?.webhookPending?.toLocaleString()} /><Metric label="Active workers" value={jobs?.activeWorkers} /><Metric label="Avg execution" value={jobs ? jobs.averageExecutionMillis.toFixed(1) : null} suffix=" ms" /></div>
    <div className="monitor-footer"><span><Database size={14} /> Live backend metrics</span><span><Layers3 size={14} /> {queue?.pendingMessages ?? 0} Redis pending</span><span><Gauge size={14} /> {jobs?.processing ?? 0} processing</span><RefreshCw size={14} /> 10s polling</div>
  </section>
}
