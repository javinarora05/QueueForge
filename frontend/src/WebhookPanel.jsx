import { useEffect, useState } from 'react'
import { Link2, Play, Plus, Trash2 } from 'lucide-react'
import { api } from './api.js'

export default function WebhookPanel({ enabled }) {
  const [endpoints, setEndpoints] = useState([])
  const [selected, setSelected] = useState(null)
  const [deliveries, setDeliveries] = useState([])
  const [notice, setNotice] = useState('')
  const [form, setForm] = useState({ name: 'orders', targetUrl: '', secret: '', subscribedEvents: 'job.completed,job.dead' })

  async function load() {
    if (!enabled) return
    try { setEndpoints((await api.listWebhooks()).data); setNotice('') } catch { setNotice('Unable to load webhook endpoints.') }
  }
  useEffect(() => { load() }, [enabled])
  async function create(event) {
    event.preventDefault()
    try {
      await api.createWebhook({ ...form, subscribedEvents: form.subscribedEvents.split(',').map(value => value.trim()).filter(Boolean) })
      setForm({ name: 'orders', targetUrl: '', secret: '', subscribedEvents: 'job.completed,job.dead' }); setNotice('Endpoint registered. Keep the signing secret private.'); await load()
    } catch (error) { setNotice(error.response?.data?.detail || 'Endpoint registration failed.') }
  }
  async function inspect(endpoint) {
    setSelected(endpoint)
    try { setDeliveries((await api.listDeliveries(endpoint.id)).data) } catch { setNotice('Unable to load delivery history.') }
  }
  async function test(endpoint) { try { await api.testWebhook(endpoint.id); setNotice('Test delivery queued asynchronously.'); await inspect(endpoint) } catch { setNotice('Unable to queue test delivery.') } }
  async function disable(endpoint) { if (!window.confirm(`Disable ${endpoint.name}?`)) return; try { await api.disableWebhook(endpoint.id); await load() } catch { setNotice('Unable to disable endpoint.') } }

  if (!enabled) return <section className="panel webhook-panel"><div className="empty-state"><Link2 size={22} /><p>Authenticate with an API key to manage webhooks.</p></div></section>
  return <section className="webhook-layout">
    <div className="panel"><div className="panel-heading"><div><p className="eyebrow">DELIVERY DESTINATIONS</p><h3>Webhook endpoints</h3></div><button className="ghost-button" onClick={load}>Refresh</button></div>
      {endpoints.length === 0 ? <div className="empty-state"><Link2 size={22} /><p>No endpoints registered.</p></div> : <div className="key-list">{endpoints.map(endpoint => <div className="key-row" key={endpoint.id} onClick={() => inspect(endpoint)}><div className="key-icon"><Link2 size={17} /></div><div className="key-meta"><strong>{endpoint.name}</strong><span>{endpoint.targetUrl} · {endpoint.subscribedEvents.join(', ')}</span></div><span className={`tag ${endpoint.status.toLowerCase()}`}>{endpoint.status}</span><button className="icon-button" title="Queue test" onClick={(event) => { event.stopPropagation(); test(endpoint) }}><Play size={15} /></button><button className="icon-button danger" title="Disable" onClick={(event) => { event.stopPropagation(); disable(endpoint) }}><Trash2 size={15} /></button></div>)}</div>}
    </div>
    <div className="panel create-panel"><div className="panel-heading"><div><p className="eyebrow">NEW DESTINATION</p><h3>Register endpoint</h3></div><Plus size={20} className="muted-icon" /></div><form onSubmit={create}><label>Name<input required value={form.name} onChange={event => setForm({ ...form, name: event.target.value })} /></label><label>Target URL<input required type="url" placeholder="https://example.com/hook" value={form.targetUrl} onChange={event => setForm({ ...form, targetUrl: event.target.value })} /></label><label>Signing secret<input required type="password" value={form.secret} onChange={event => setForm({ ...form, secret: event.target.value })} /></label><label>Events<input required value={form.subscribedEvents} onChange={event => setForm({ ...form, subscribedEvents: event.target.value })} /></label><button className="primary-button"><Plus size={17} /> Register</button></form></div>
    {selected && <div className="panel delivery-panel"><div className="panel-heading"><div><p className="eyebrow">DELIVERY HISTORY</p><h3>{selected.name}</h3></div></div>{deliveries.length === 0 ? <div className="empty-state"><p>No deliveries yet.</p></div> : <div className="delivery-list">{deliveries.map(delivery => <div className="delivery-row" key={delivery.id}><span className={`tag ${delivery.status.toLowerCase()}`}>{delivery.status}</span><span>{delivery.eventType}</span><span>{delivery.attemptCount}/{delivery.maxAttempts} attempts</span><span>{delivery.lastResponseStatus || '—'}</span></div>)}</div>}</div>}
    {notice && <div className="notice">{notice}</div>}
  </section>
}
