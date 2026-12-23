import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { dashboardService } from '../../services/dashboardService';
import type { DriverDashboard } from '../../types/avis';
import { formatDateTime, formatPercent } from '../../utils/format';
import { TrustBadge } from '../shared/Badges';

export default function DriverDashboardScreen({ userId }: { userId: string }) {
  const [driverIdInput, setDriverIdInput] = useState(userId);
  const [activeDriverId, setActiveDriverId] = useState(userId);
  const [dashboard, setDashboard] = useState<DriverDashboard | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setDriverIdInput(userId);
    setActiveDriverId(userId);
  }, [userId]);

  const loadDashboard = useCallback(async (id: string) => {
    const trimmed = id.trim();
    if (!trimmed) return;
    setLoading(true);
    setError(null);
    try {
      const data = await dashboardService.getDriverDashboard(trimmed);
      setDashboard(data);
    } catch (err) {
      setDashboard(null);
      setError(err instanceof Error ? err.message : 'Erreur lors du chargement du tableau de bord');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (activeDriverId.trim()) {
      loadDashboard(activeDriverId);
    }
  }, [activeDriverId, loadDashboard]);

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    setActiveDriverId(driverIdInput.trim());
  };

  return (
    <div className="stack">
      <section className="card">
        <form onSubmit={handleSubmit} className="form-row">
          <div className="form-group">
            <label htmlFor="dash-driver-id">Identifiant conducteur</label>
            <input
              id="dash-driver-id"
              className="input"
              value={driverIdInput}
              onChange={(e) => setDriverIdInput(e.target.value)}
              placeholder="UUID ou ID du conducteur"
              required
            />
          </div>
          <button type="submit" className="primary" disabled={loading || !driverIdInput.trim()}>
            <i className={`ti ${loading ? 'ti-loader-2 spin' : 'ti-chart-bar'}`} />
            Charger le tableau de bord
          </button>
        </form>
      </section>

      {error && (
        <div className="alert" role="alert">
          <i className="ti ti-alert-circle" />
          <span>{error}</span>
        </div>
      )}

      {loading && !dashboard ? (
        <div className="loading-box">
          <i className="ti ti-loader-2 spin" />
          <p>Agrégation des trajets, réservations et avis du conducteur…</p>
        </div>
      ) : !dashboard ? (
        <div className="empty">
          <i className="ti ti-steering-wheel" />
          <h3>Aucun tableau de bord affiché</h3>
          <p>Indiquez un identifiant conducteur pour visualiser ses performances.</p>
        </div>
      ) : (
        <>
          <div className="kpi-grid">
            <div className="kpi">
              <div className="kpi-label">Score de confiance</div>
              <div className="kpi-value">
                {dashboard.trustScore !== null ? `${Math.round(dashboard.trustScore)} / 100` : '—'}
              </div>
              <div className="kpi-sub">
                <TrustBadge level={dashboard.level} />
              </div>
            </div>

            <div className="kpi">
              <div className="kpi-label">Trajets publiés</div>
              <div className="kpi-value">{dashboard.totalRides}</div>
              <div className="kpi-sub">{dashboard.totalReviews} avis reçus</div>
            </div>

            <div className="kpi">
              <div className="kpi-label">Places</div>
              <div className="kpi-value">
                {dashboard.totalSeatsBooked} / {dashboard.totalSeatsOffered}
              </div>
              <div className="kpi-sub">Réservées / offertes</div>
            </div>

            <div className="kpi">
              <div className="kpi-label">Remplissage global</div>
              <div className="kpi-value">{formatPercent(dashboard.globalFillRate)}</div>
              <div className="kpi-sub">
                <div className="bar-track" style={{ marginTop: 6 }}>
                  <div
                    className="bar-fill"
                    style={{
                      width: `${Math.min(
                        100,
                        dashboard.globalFillRate <= 1 ? dashboard.globalFillRate * 100 : dashboard.globalFillRate,
                      )}%`,
                    }}
                  />
                </div>
              </div>
            </div>
          </div>

          <section className="card">
            <h3 style={{ marginTop: 0 }}>Détail par trajet ({dashboard.rides.length})</h3>
            {dashboard.rides.length === 0 ? (
              <p className="muted">Ce conducteur n'a encore publié aucun trajet.</p>
            ) : (
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>Trajet</th>
                      <th>Départ</th>
                      <th>Remplissage</th>
                      <th>Note moyenne</th>
                      <th>Signalement</th>
                    </tr>
                  </thead>
                  <tbody>
                    {dashboard.rides.map((ride) => {
                      const pct = ride.fillRate <= 1 ? Math.round(ride.fillRate * 100) : Math.round(ride.fillRate);
                      return (
                        <tr key={ride.rideId} className={ride.flagged ? 'flagged-row' : undefined}>
                          <td>
                            <strong>{ride.fromCity} → {ride.toCity}</strong>
                            <div className="muted mono">{ride.rideId}</div>
                          </td>
                          <td>{formatDateTime(ride.departure)}</td>
                          <td style={{ minWidth: 160 }}>
                            <div className="row-between" style={{ fontSize: 12, marginBottom: 4 }}>
                              <span>{ride.seatsBooked} / {ride.seatsTotal} places</span>
                              <strong>{pct} %</strong>
                            </div>
                            <div className="bar-track">
                              <div className={`bar-fill ${ride.flagged ? 'warn' : ''}`} style={{ width: `${Math.min(100, pct)}%` }} />
                            </div>
                          </td>
                          <td>
                            {ride.averageRating !== null ? (
                              <span>
                                <strong>{ride.averageRating.toFixed(1)}</strong> / 5 ({ride.reviewCount})
                              </span>
                            ) : (
                              <span className="muted">Aucun avis</span>
                            )}
                          </td>
                          <td>
                            {ride.flagged ? (
                              <span className="badge red">
                                <i className="ti ti-flag" /> Signalé
                              </span>
                            ) : (
                              <span className="badge green">
                                <i className="ti ti-check" /> Normal
                              </span>
                            )}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </>
      )}
    </div>
  );
}
