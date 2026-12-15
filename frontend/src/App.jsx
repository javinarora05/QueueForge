import { useEffect, useState } from 'react'
import { Activity, AlertTriangle, Copy, KeyRound, LayoutDashboard, Plus, ShieldCheck, Trash2 } from 'lucide-react'
import { api as endpoints, rateLimitHeaders, setApiKey } from './api.js'
import WebhookPanel from './WebhookPanel.jsx'
import MonitoringPanel from './MonitoringPanel.jsx'

function App() {
  const [key, setKey] = useState('')
  const [keys, setKeys] = useState([])
  const [newKey, setNewKey] = useState(null)
  const [name, setName] = useState('local-development')
  const [notice, setNotice] = useState(null)
  const [loading, setLoading] = useState(false)
  const [rate, setRate] = useState({})

  useEffect(() => { setApiKey(key) }, [key])

  async function loadKeys() {
    setLoading(true)
    try {
      const response = await endpoints.listKeys()
      setKeys(response.data)
      setRate(rateLimitHeaders(response))
      setNotice(null)
    } catch (error) {
      setRate(rateLimitHeaders(error.response))
      setNotice(error.response?.status === 429 ? 'Rate limit reached. Wait for Retry-After before making another request.' : 'Unable to load API keys. Check the API key and backend status.')
    } finally { setLoading(false) }
  }

  async function createKey(event) {
    event.preventDefault()
    try {
      const response = await endpoints.createKey({ name })
      setNewKey(response.data.rawKey)
      setRate(rateLimitHeaders(response))
      await loadKeys()
    } catch (error) {
      setNotice(error.response?.status === 429 ? 'Rate limit reached. Retry later.' : 'Key creation failed.')
    }
  }

  async function revoke(id) {
    if (!window.confirm('Revoke this API key? Existing requests using it will stop working.')) return
    try { await endpoints.revokeKey(id); await loadKeys() } catch { setNotice('Key revocation failed.') }
  }

  function copyKey() {
    if (newKey) navigator.clipboard.writeText(newKey)
  }

  return <div className="app-shell">
    <aside className="sidebar">
      <div className="brand"><div className="brand-mark">Q</div><span>QueueForge</span></div>
      <nav><a className="nav-item active"><LayoutDashboard size={17} /> Overview</a><a className="nav-item"><KeyRound size={17} /> API Keys</a><a className="nav-item"><Activity size={17} /> Rate Limits</a></nav>
      <div className="sidebar-footer"><ShieldCheck size={16} /> Tenant-isolated workspace</div>
    </aside>
    <main className="content">
      <header className="topbar"><div><p className="eyebrow">SECURITY CONSOLE</p><h1>API keys</h1></div><div className="status-pill"><span /> Tenant protected</div></header>
      <section className="hero-card"><div><p className="eyebrow purple">AUTHENTICATED TENANT</p><h2>Control access to your QueueForge workspace.</h2><p className="muted">Keys are hashed at rest and shown only once when created. Keep the raw value out of source control.</p></div><KeyRound className="hero-icon" size={56} /></section>
      <WebhookPanel enabled={Boolean(key)} />
      <MonitoringPanel enabled={Boolean(key)} />
      <section className="grid">
        <div className="panel"><div className="panel-heading"><div><p className="eyebrow">CREDENTIALS</p><h3>Active API keys</h3></div><button className="ghost-button" onClick={loadKeys} disabled={!key || loading}>{loading ? 'Loading…' : 'Refresh'}</button></div>
          {!key ? <div className="empty-state"><AlertTriangle size={22} /><p>Enter a tenant API key to manage credentials.</p></div> : keys.length === 0 ? <div className="empty-state"><KeyRound size={22} /><p>No API keys found.</p></div> : <div className="key-list">{keys.map(item => <div className="key-row" key={item.id}><div className="key-icon"><KeyRound size={17} /></div><div className="key-meta"><strong>{item.name}</strong><span>{item.keyPrefix}•••••••• · created {new Date(item.createdAt).toLocaleDateString()}</span></div><span className={`tag ${item.status.toLowerCase()}`}>{item.status}</span>{item.status === 'ACTIVE' && <button className="icon-button danger" title="Revoke" onClick={() => revoke(item.id)}><Trash2 size={17} /></button>}</div>)}</div>}
        </div>
        <div className="panel create-panel"><div className="panel-heading"><div><p className="eyebrow">NEW CREDENTIAL</p><h3>Create API key</h3></div><Plus size={20} className="muted-icon" /></div><form onSubmit={createKey}><label>Key name<input value={name} onChange={event => setName(event.target.value)} required /></label><button className="primary-button" disabled={!key}><Plus size={17} /> Create key</button></form><p className="form-note">The raw key is returned once and never stored by this dashboard.</p></div>
      </section>
      {newKey && <section className="one-time"><div><p className="eyebrow purple">ONE-TIME SECRET</p><h3>Copy your new API key now</h3><p className="muted">QueueForge cannot display this value again after you close this message.</p></div><div className="secret-row"><code>{newKey}</code><button className="icon-button" onClick={copyKey}><Copy size={17} /></button></div></section>}
      {notice && <div className="notice"><AlertTriangle size={17} /> {notice}</div>}
      <footer><span>Rate limit: {rate.remaining ?? '—'} remaining</span><span>QueueForge API security</span></footer>
    </main>
  </div>
}

export default App
