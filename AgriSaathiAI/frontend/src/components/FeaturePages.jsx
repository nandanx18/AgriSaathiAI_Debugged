import { useEffect, useState } from "react";

const API = (import.meta.env.VITE_API_BASE_URL || "").replace(/\/$/, "");

const KARNATAKA_CITIES = {
  "Bengaluru, Karnataka": [12.9716, 77.5946],
  "Mysuru, Karnataka": [12.2958, 76.6394],
  "Mandya, Karnataka": [12.5218, 76.8951],
  "Kolar, Karnataka": [13.1362, 78.1291],
  "Dharwad, Karnataka": [15.4589, 75.0078],
};

async function request(path, options = {}) {
  const token = localStorage.getItem("farmsense_session_token");
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 15000);
  try {
    const response = await fetch(`${API}${path}`, {
      ...options,
      signal: controller.signal,
      headers: {
        ...(options.body ? { "Content-Type": "application/json" } : {}),
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...(options.headers || {}),
      },
    });
    const text = await response.text();
    let data = {};
    if (text) {
      try {
        data = JSON.parse(text);
      } catch {
        data = { detail: text.slice(0, 200) };
      }
    }
    if (!response.ok) throw new Error(data.detail || "Request failed");
    return data;
  } catch (err) {
    if (err.name === "AbortError") throw new Error("Request timed out.");
    throw err;
  } finally {
    clearTimeout(timeout);
  }
}

function Page({ eyebrow, title, children }) {
  return (
    <main className="page-shell feature-page">
      <div className="eyebrow">{eyebrow}</div>
      <h1 className="section-title">{title}</h1>
      {children}
    </main>
  );
}

export function WeatherPage({ farm, updateFarm }) {
  const [location, setLocation] = useState(farm.location || "Bengaluru, Karnataka");
  const [status, setStatus] = useState("");
  const [loading, setLoading] = useState(false);
  const [weather, setWeather] = useState(null);

  async function fetchCoordsWeather(latitude, longitude, label) {
    setLoading(true);
    setStatus("");
    try {
      const url =
        `https://api.open-meteo.com/v1/forecast?latitude=${latitude}&longitude=${longitude}` +
        "&current=temperature_2m,relative_humidity_2m,precipitation,wind_speed_10m&timezone=auto";
      const response = await fetch(url);
      if (!response.ok) throw new Error("Weather service unavailable.");
      const data = await response.json();
      setWeather(data);
      setStatus(`Live weather loaded for ${label}`);
      updateFarm("location", label);
      if (data.current?.temperature_2m != null) {
        updateFarm("temperature", Math.round(data.current.temperature_2m));
      }
      if (data.current?.relative_humidity_2m != null) {
        updateFarm("humidity", Math.round(data.current.relative_humidity_2m));
      }
      if (data.current?.precipitation != null) {
        updateFarm("rainNext24", Number(data.current.precipitation));
      }
    } catch (err) {
      setStatus(err.message);
    } finally {
      setLoading(false);
    }
  }

  async function loadGpsWeather() {
    setLoading(true);
    setStatus("");
    try {
      const pos = await new Promise((resolve, reject) =>
        navigator.geolocation.getCurrentPosition(resolve, reject, { timeout: 10000 })
      );
      await fetchCoordsWeather(
        pos.coords.latitude,
        pos.coords.longitude,
        location || "Current location"
      );
    } catch (err) {
      setStatus(
        err.code === 1
          ? "Location permission denied. Pick a city below or use manual Farm Profile values."
          : err.message
      );
      setLoading(false);
    }
  }

  function loadSelectedCity() {
    const coords = KARNATAKA_CITIES[location] || KARNATAKA_CITIES["Bengaluru, Karnataka"];
    fetchCoordsWeather(coords[0], coords[1], location);
  }

  return (
    <Page eyebrow="LIVE FORECAST" title="Weather & Farm Alerts">
      <div className="feature-toolbar">
        <select value={location} onChange={(e) => setLocation(e.target.value)}>
          {Object.keys(KARNATAKA_CITIES).map((city) => (
            <option key={city} value={city}>
              {city}
            </option>
          ))}
        </select>
        <button className="primary-button" onClick={loadSelectedCity} disabled={loading}>
          {loading ? "Loading..." : "Load City Weather"}
        </button>
        <button className="secondary-button" onClick={loadGpsWeather} disabled={loading}>
          Use My GPS
        </button>
      </div>
      {status && <div className="feature-success">{status}</div>}
      {weather ? (
        <>
          <div className="metric-grid">
            <div className="metric-card">
              <span>Temperature</span>
              <strong>{weather.current?.temperature_2m ?? "--"} °C</strong>
            </div>
            <div className="metric-card">
              <span>Humidity</span>
              <strong>{weather.current?.relative_humidity_2m ?? "--"}%</strong>
            </div>
            <div className="metric-card">
              <span>Rain now</span>
              <strong>{weather.current?.precipitation ?? "--"} mm</strong>
            </div>
            <div className="metric-card">
              <span>Wind</span>
              <strong>{weather.current?.wind_speed_10m ?? "--"} km/h</strong>
            </div>
          </div>
          <div className="feature-card">
            <h3>Farming note</h3>
            <p>
              Use rainfall and soil moisture together before irrigating. Avoid spraying during rain
              or strong wind, and values loaded here automatically sync with your Farm Profile.
            </p>
            <small>Updated: {weather.current?.time || "N/A"} • Source: Open-Meteo</small>
          </div>
        </>
      ) : (
        <div className="feature-empty">
          Choose a region or use your GPS location to load live Open-Meteo readings.
        </div>
      )}
    </Page>
  );
}

export function AccountPage({ user, demoMode = false, history = [], onUserUpdated }) {
  const [name, setName] = useState(user?.name || "");
  const [email, setEmail] = useState(user?.email || "");
  const [notes, setNotes] = useState(() => localStorage.getItem("agrisaathi_notes") || "");
  const [savedItems, setSavedItems] = useState(history);
  const [feedback, setFeedback] = useState("");

  useEffect(() => {
    setSavedItems(history);
  }, [history]);

  useEffect(() => {
    const token = localStorage.getItem("farmsense_session_token");
    if (!token) return;
    request("/api/workspace/notes")
      .then((res) => {
        if (typeof res.notes === "string" && res.notes) setNotes(res.notes);
      })
      .catch(() => {});
    request("/api/workspace/decisions")
      .then((res) => {
        if (Array.isArray(res.items) && res.items.length > 0) {
          setSavedItems(
            res.items.map((item) => ({
              time: item.created_at,
              crop: item.crop,
              stage: item.stage,
              action: item.action,
              riskLevel: item.risk_level,
            }))
          );
        }
      })
      .catch(() => {});
  }, [demoMode]);

  async function saveProfile(e) {
    e.preventDefault();
    setFeedback("");
    try {
      const res = await request("/api/auth/profile", {
        method: "PUT",
        body: JSON.stringify({ name: name.trim(), email: email.trim() }),
      });
      if (res.user && onUserUpdated) onUserUpdated(res.user);
      setFeedback("Account profile saved.");
    } catch (err) {
      setFeedback(err.message);
    }
  }

  async function saveNotes() {
    localStorage.setItem("agrisaathi_notes", notes);
    const token = localStorage.getItem("farmsense_session_token");
    if (token) {
      try {
        await request("/api/workspace/notes", {
          method: "PUT",
          body: JSON.stringify({ notes }),
        });
      } catch {
        // local copy saved
      }
    }
    setFeedback("Field notes saved.");
  }

  return (
    <Page eyebrow="PRIVATE WORKSPACE" title="My Workspace">
      <form className="feature-card feature-form" onSubmit={saveProfile}>
        <h3>Farmer Account</h3>
        <input value={name} onChange={(e) => setName(e.target.value)} placeholder="Name" required />
        <input
          value={email}
          onChange={(e) => setEmail(e.target.value)}
          placeholder="Email"
          type="email"
          required
        />
        <button className="primary-button" type="submit">
          Save Profile
        </button>
      </form>

      <div className="feature-card feature-form">
        <h3>Personal Field Notes</h3>
        <textarea
          rows={4}
          value={notes}
          onChange={(e) => setNotes(e.target.value)}
          placeholder="Write irrigation reminders, observations, or crop notes..."
        />
        <button className="secondary-button" type="button" onClick={saveNotes}>
          Save Notes
        </button>
      </div>

      {feedback && <div className="feature-success">{feedback}</div>}

      <div className="feature-card">
        <h3>Saved Farm Decisions ({savedItems.length})</h3>
        {savedItems.length === 0 ? (
          <p>No saved decisions yet. Save a recommendation from the Dashboard to track it here.</p>
        ) : (
          <div className="feature-grid">
            {savedItems.map((item, idx) => (
              <article className="feature-card" key={`${item.time}-${idx}`}>
                <span className="feature-tag">{item.riskLevel}</span>
                <h3>
                  {item.crop} - {item.stage}
                </h3>
                <p>{item.action}</p>
                <small>{item.time}</small>
              </article>
            ))}
          </div>
        )}
      </div>
    </Page>
  );
}
