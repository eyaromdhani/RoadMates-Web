import { useCallback, useEffect, useState } from 'react';
import { api } from '../api.js';
import { money } from '../format.js';
import './PaymentTab.css';

const emptyData = { rides: [], bookings: [], reviews: [], incidents: [], rewards: [] };
const arrayOf = (value) => Array.isArray(value) ? value : Array.isArray(value?.content) ? value.content : Array.isArray(value?.data) ? value.data : [];
const recordId = (item) => item.id ?? item.bookingId ?? item.rideId ?? item._id ?? '—';
const dateLabel = (value) => value ? new Date(value).toLocaleDateString('fr-TN') : 'Date non indiquée';
const nextDateTime = () => {
  const date = new Date(Date.now() + 24 * 60 * 60 * 1000);
  date.setMinutes(0, 0, 0);
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}T${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`;
};

export default function PaymentTab({ userId, notify, preselectedBookingId = '' }) {
  const [wallet, setWallet] = useState(undefined);
  const [payments, setPayments] = useState([]);
  const [transactions, setTransactions] = useState([]);
  const [notifications, setNotifications] = useState([]);
  const [services, setServices] = useState(emptyData);
  const [serviceErrors, setServiceErrors] = useState({});
  const [paymentError, setPaymentError] = useState('');
  const [busy, setBusy] = useState(false);
  const [amount, setAmount] = useState('50');
  const [description, setDescription] = useState('Recharge de démonstration');
  const [bookingId, setBookingId] = useState('');
  const [stopCity, setStopCity] = useState('');
  const [refundBookingId, setRefundBookingId] = useState('');
  const [refundReason, setRefundReason] = useState('Annulation demandée par le voyageur');
  const [rideId, setRideId] = useState('');
  const [tripFrom, setTripFrom] = useState('Tunis');
  const [tripTo, setTripTo] = useState('Sfax');
  const [tripDeparture, setTripDeparture] = useState(nextDateTime);
  const [tripSeats, setTripSeats] = useState('3');
  const [tripPrice, setTripPrice] = useState('25');
  const [managedRideId, setManagedRideId] = useState('');
  const [managedRideStatus, setManagedRideStatus] = useState('STARTED');

  useEffect(() => {
    if (preselectedBookingId) setBookingId(String(preselectedBookingId));
  }, [preselectedBookingId]);

  const refresh = useCallback(async () => {
    setBusy(true);
    const calls = await Promise.allSettled([
      api.wallet(userId),
      api.paymentHistory(userId),
      api.paymentTransactions(userId),
      api.paymentNotifications(userId),
      api.paymentServiceRides(),
      api.paymentServiceBookings(),
      api.paymentServiceReviews(),
      api.paymentServiceIncidents(),
      api.paymentServiceRewards(),
    ]);
    const value = (index, fallback) => calls[index].status === 'fulfilled' ? calls[index].value : fallback;
    const errors = {};
    if (calls[0].status === 'fulfilled') setWallet(calls[0].value);
    else if (calls[0].reason?.status === 404) setWallet(null);
    else { setWallet(undefined); errors.wallet = calls[0].reason?.message || 'Paiement est indisponible.'; }
    setPayments(arrayOf(value(1, [])));
    setTransactions(arrayOf(value(2, [])));
    setNotifications(arrayOf(value(3, [])));
    setServices({
      rides: arrayOf(value(4, [])),
      bookings: arrayOf(value(5, [])),
      reviews: arrayOf(value(6, [])),
      incidents: arrayOf(value(7, [])),
      rewards: arrayOf(value(8, [])),
    });
    const names = ['wallet', 'payments', 'transactions', 'notifications', 'rides', 'bookings', 'reviews', 'incidents', 'rewards'];
    calls.forEach((call, index) => {
      if (call.status === 'rejected' && !(index === 0 && call.reason?.status === 404)) {
        errors[names[index]] = call.reason?.message || 'Service indisponible.';
      }
    });
    setServiceErrors(errors);
    setPaymentError(errors.wallet || errors.payments || errors.transactions || '');
    setBusy(false);
  }, [userId]);

  useEffect(() => { refresh(); }, [refresh]);

  async function runAction(action, success) {
    setBusy(true);
    try {
      await action();
      notify(success, 'green');
      await refresh();
    } catch (error) {
      notify(error.message || 'L’opération Paiement a échoué.', 'red');
      setBusy(false);
    }
  }

  const createWallet = () => runAction(() => api.createWallet(userId), 'Portefeuille créé.');
  const deposit = (event) => {
    event.preventDefault();
    runAction(() => api.depositToWallet(userId, Number(amount), description), 'Portefeuille rechargé.');
  };
  const escrow = (event) => {
    event.preventDefault();
    runAction(() => api.payBookingEscrow(userId, bookingId.trim(), stopCity.trim()), 'Paiement sécurisé créé et réservation transmise.');
  };
  const refund = (event) => {
    event.preventDefault();
    runAction(() => api.cancelBookingAndRefund(userId, refundBookingId.trim(), refundReason.trim()), 'Annulation et remboursement traités.');
  };
  const settle = (event) => {
    event.preventDefault();
    runAction(() => api.settleRidePayment(rideId.trim()), 'Règlement du trajet demandé.');
  };

  const createTripAndBooking = (event) => {
    event.preventDefault();
    if (!/^\d+$/.test(String(userId))) {
      notify('Choisissez un passager numérique (par exemple Passager 5) pour créer une réservation.', 'red');
      return;
    }
    runAction(async () => {
      const departureDatetime = `${tripDeparture}:00`;
      const driverId = '00000001-0001-0001-0001-000000000001';
      const vehicles = arrayOf(await api.paymentServiceVehicles());
      let vehicle = vehicles.find((item) =>
        String(item.ownerId).toLowerCase() === driverId && Number(item.seatsCount || 0) >= Number(tripSeats));
      if (!vehicle) {
        vehicle = await api.createPaymentVehicle({
          ownerId: driverId,
          brand: 'Toyota',
          model: 'RoadMates Demo',
          color: 'Blanc',
          plateNumber: `PAY-${Date.now().toString().slice(-8)}`,
          seatsCount: Math.max(4, Number(tripSeats)),
        });
      }
      const ride = await api.createPaymentRide({
        driverId,
        vehicle: { id: vehicle.id },
        fromCity: tripFrom.trim(),
        toCity: tripTo.trim(),
        departureDatetime,
        seatsTotal: Number(tripSeats),
        pricePerSeat: Number(tripPrice),
        status: 'OPEN',
      });
      const newRideId = ride.id ?? ride.rideId;
      if (newRideId === undefined || newRideId === null) {
        throw new Error('Trajet créé sans identifiant; impossible de préparer la réservation.');
      }
      const booking = await api.createPaymentBooking(newRideId, userId, 1);
      setBookingId(String(booking.id ?? booking.bookingId ?? ''));
    }, 'Trajet créé et réservation réelle enregistrée. Vous pouvez maintenant la protéger dans Paiement.');
  };

  const changeRideStatus = (event) => {
    event.preventDefault();
    const start = managedRideStatus === 'STARTED';
    runAction(
      () => start ? api.startPaymentRide(managedRideId) : api.completePaymentRide(managedRideId),
      start ? 'Trajet démarré.' : 'Trajet terminé. Vous pouvez maintenant lancer son règlement.',
    );
  };

  const unread = notifications.filter((item) => !item.read).length;
  const servicesOnline = Object.keys(services).filter((key) => !serviceErrors[key]).length;
  const passengerBookings = services.bookings.filter((item) => String(item.passengerId) === String(userId));
  const ridesWithActions = services.rides.filter((item) => item.id !== undefined && item.id !== null);

  return (
    <div className="payment-view">
      <section className="pv-wallet">
        <div>
          <span className="pv-kicker">PORTEFEUILLE · TND · VOYAGEUR {userId}</span>
          <h2>{wallet ? money(wallet.balance) : wallet === null ? 'Portefeuille non créé' : '— TND'}</h2>
          <p>Escrow de réservation, remboursements et versements de trajet, depuis le service Paiement.</p>
        </div>
        {wallet === null ? (
          <button className="primary" onClick={createWallet} disabled={busy}>Créer mon portefeuille</button>
        ) : (
          <button className="ghost" onClick={refresh} disabled={busy}>{busy ? 'Actualisation…' : 'Actualiser'}</button>
        )}
      </section>

      {paymentError && <div className="pv-error" role="status">{paymentError} Vérifiez que Gateway et Paiement sont démarrés.</div>}

      <div className="pv-metrics">
        <Metric label="Paiements" value={payments.length} />
        <Metric label="Opérations portefeuille" value={transactions.length} />
        <Metric label="Alertes non lues" value={unread} />
        <Metric label="Sources de données" value={servicesOnline} />
      </div>

      <div className="pv-action-grid">
        <section className="pv-card">
          <div className="pv-card-head"><div><small>PORTEFEUILLE</small><h3>Ajouter du crédit</h3></div><i className="ti ti-wallet" /></div>
          <form className="pv-form" onSubmit={deposit}>
            <label>Montant (TND)<input min="1" max="1000" step="0.01" type="number" value={amount} onChange={(e) => setAmount(e.target.value)} required /></label>
            <label>Description<input value={description} onChange={(e) => setDescription(e.target.value)} maxLength="120" /></label>
            <button className="primary" disabled={busy || !wallet}>Recharger le portefeuille</button>
            {!wallet && <small>Créez d’abord votre portefeuille pour pouvoir le recharger.</small>}
          </form>
        </section>

        <section className="pv-card">
          <div className="pv-card-head"><div><small>RÉSERVATION + TRAJET + FIDÉLITÉ</small><h3>Protéger un paiement</h3></div><i className="ti ti-shield-check" /></div>
          <form className="pv-form" onSubmit={escrow}>
            <label>Réservation de {userId}
              <select value={bookingId} onChange={(e) => setBookingId(e.target.value)} required>
                <option value="">Choisir une réservation réelle</option>
                {passengerBookings.map((item) => <option key={recordId(item)} value={recordId(item)}>#{recordId(item)} · trajet {item.ride?.id ?? item.rideId ?? '—'} · {item.status || 'réservation'}</option>)}
              </select>
            </label>
            <label>Ville d’arrêt (facultatif)<input value={stopCity} onChange={(e) => setStopCity(e.target.value)} placeholder="Sousse" /></label>
            <button className="primary" disabled={busy}>Confirmer avec paiement protégé</button>
            {!passengerBookings.length && <small>Aucune réservation pour ce passager. Créez-en une dans le formulaire ci-dessous ou choisissez Passager 5 pour les données existantes.</small>}
          </form>
        </section>

        <section className="pv-card">
          <div className="pv-card-head"><div><small>TRAJETS + RÉSERVATIONS</small><h3>Créer un trajet de démonstration</h3></div><i className="ti ti-route" /></div>
          <form className="pv-form" onSubmit={createTripAndBooking}>
            <div className="pv-form-row">
              <label>Départ<input value={tripFrom} onChange={(e) => setTripFrom(e.target.value)} maxLength="80" required /></label>
              <label>Arrivée<input value={tripTo} onChange={(e) => setTripTo(e.target.value)} maxLength="80" required /></label>
            </div>
            <label>Date et heure<input type="datetime-local" min={nextDateTime()} value={tripDeparture} onChange={(e) => setTripDeparture(e.target.value)} required /></label>
            <div className="pv-form-row">
              <label>Places<input type="number" min="1" max="8" value={tripSeats} onChange={(e) => setTripSeats(e.target.value)} required /></label>
              <label>Prix par place (TND)<input type="number" min="1" step="0.01" value={tripPrice} onChange={(e) => setTripPrice(e.target.value)} required /></label>
            </div>
            <button className="primary" disabled={busy || !/^\d+$/.test(String(userId))}>Créer le trajet et réserver une place</button>
            {!/^\d+$/.test(String(userId)) && <small>Sélectionnez un passager numérique pour enregistrer la réservation.</small>}
          </form>
        </section>

        <section className="pv-card">
          <div className="pv-card-head"><div><small>GESTION TRAJETS</small><h3>Démarrer ou terminer un trajet réel</h3></div><i className="ti ti-adjustments" /></div>
          <form className="pv-form" onSubmit={changeRideStatus}>
            <label>Trajet
              <select value={managedRideId} onChange={(e) => setManagedRideId(e.target.value)} required>
                <option value="">Choisir un trajet</option>
                {ridesWithActions.map((item) => <option key={item.id} value={item.id}>#{item.id} · {item.fromCity || item.startCity || 'Départ'} → {item.toCity || item.endCity || 'Arrivée'} · {item.status}</option>)}
              </select>
            </label>
            <label>Action
              <select value={managedRideStatus} onChange={(e) => setManagedRideStatus(e.target.value)}>
                <option value="STARTED">Démarrer le trajet</option>
                <option value="COMPLETED">Terminer le trajet</option>
              </select>
            </label>
            <button className="ghost" disabled={busy || !managedRideId}>Exécuter l’action</button>
            <small>Le démarrage exige une réservation confirmée et l’ouverture de la fenêtre de départ. Terminez ensuite le trajet avant de lancer son règlement.</small>
          </form>
        </section>

        <section className="pv-card">
          <div className="pv-card-head"><div><small>RÉSERVATION</small><h3>Annuler et rembourser</h3></div><i className="ti ti-receipt-refund" /></div>
          <form className="pv-form" onSubmit={refund}>
            <label>ID de réservation<input value={refundBookingId} onChange={(e) => setRefundBookingId(e.target.value)} placeholder="Ex. 12" required /></label>
            <label>Motif<input value={refundReason} onChange={(e) => setRefundReason(e.target.value)} maxLength="180" required /></label>
            <button className="ghost" disabled={busy}>Calculer le remboursement</button>
          </form>
        </section>

        <section className="pv-card">
          <div className="pv-card-head"><div><small>TRAJET + INCIDENTS + AVIS + NOTIFICATION</small><h3>Régler un trajet terminé</h3></div><i className="ti ti-route" /></div>
          <form className="pv-form" onSubmit={settle}>
            <label>ID du trajet
              <select value={rideId} onChange={(e) => setRideId(e.target.value)} required>
                <option value="">Choisir un trajet</option>
                {ridesWithActions.map((item) => <option key={item.id} value={item.id}>#{item.id} · {item.fromCity || item.startCity || 'Départ'} → {item.toCity || item.endCity || 'Arrivée'} · {item.status}</option>)}
              </select>
            </label>
            <button className="primary" disabled={busy}>Lancer le règlement</button>
            <small>Le versement est vérifié avec Trajets, Incidents, Avis et Notification.</small>
          </form>
        </section>
      </div>

      <div className="pv-lower-grid">
        <section className="pv-card">
          <div className="pv-card-head"><div><small>ACTIVITÉ</small><h3>Historique des paiements</h3></div><span className="pv-count">{payments.length}</span></div>
          {payments.length ? <div className="pv-list">{payments.slice(0, 6).map((item, index) => (
            <div className="pv-list-row" key={item.id || index}>
              <span className="pv-icon"><i className="ti ti-credit-card" /></span>
              <div><b>Réservation {item.bookingId ?? item.reservationId ?? '—'}</b><small>{item.status || item.state || 'Paiement'} · {dateLabel(item.createdAt || item.paidAt)}</small></div>
              <strong>{money(item.amount ?? item.totalAmount ?? 0)}</strong>
            </div>
          ))}</div> : <p className="pv-empty">{serviceErrors.payments ? serviceErrors.payments : 'Les paiements apparaîtront après une réservation protégée.'}</p>}
        </section>

        <section className="pv-card">
          <div className="pv-card-head"><div><small>ALERTES DU VOYAGEUR</small><h3>Notifications</h3></div><span className="pv-count">{notifications.length}</span></div>
          {notifications.length ? <div className="pv-list">{notifications.slice(0, 6).map((item, index) => {
            const id = item.id ?? item._id;
            return <div className="pv-list-row" key={id || index}>
              <span className={item.read ? 'pv-icon read' : 'pv-icon'}><i className="ti ti-bell" /></span>
              <div><b>{item.title || item.type || 'Alerte RoadMates'}</b><small>{item.message || item.description || dateLabel(item.createdAt)}</small></div>
              {!item.read && id && <button className="pv-read" onClick={() => runAction(() => api.markPaymentNotificationRead(id), 'Notification marquée comme lue.')}>Lire</button>}
            </div>;
          })}</div> : <p className="pv-empty">{serviceErrors.notifications ? serviceErrors.notifications : 'Aucune notification pour ce voyageur.'}</p>}
        </section>
      </div>

      <h2 className="section">Données des services connectés</h2>
      <div className="pv-service-grid">
        <ServiceCard title="Trajets" icon="ti-route" items={services.rides} error={serviceErrors.rides} render={(item) => (
          <><b>{item.startCity || item.fromCity || item.departureCity || item.origin || 'Trajet'} → {item.endCity || item.toCity || item.destinationCity || item.destination || 'Destination'}</b><small>ID {recordId(item)} · {item.status || item.departureDatetime || item.departureAt || 'Trajet'}</small></>
        )} />
        <ServiceCard title="Réservations" icon="ti-ticket" items={services.bookings} error={serviceErrors.bookings} render={(item) => (
          <><b>Réservation {recordId(item)}</b><small>ID {recordId(item)} · {item.status || item.state || item.passengerId || 'Réservation'}</small></>
        )} />
        <ServiceCard title="Avis" icon="ti-star" items={services.reviews} error={serviceErrors.reviews} render={(item) => (
          <><b>Note {item.rating ?? item.score ?? '—'} / 5</b><small>{item.comment || item.message || `Avis ${recordId(item)}`}</small></>
        )} />
        <ServiceCard title="Incidents" icon="ti-alert-triangle" items={services.incidents} error={serviceErrors.incidents} render={(item) => (
          <><b>{item.title || item.type || `Incident ${recordId(item)}`}</b><small>{item.severity || item.status || item.description || 'Suivi sécurité'}</small></>
        )} />
        <ServiceCard title="Récompenses fidélité" icon="ti-gift" items={services.rewards} error={serviceErrors.rewards} render={(item) => (
          <><b>{item.name || item.title || `Récompense ${recordId(item)}`}</b><small>{item.pointsCost ?? item.cost ?? item.description ?? 'Catalogue Fidélité'}</small></>
        )} />
      </div>

      <section className="pv-card pv-transactions">
        <div className="pv-card-head"><div><small>PORTEFEUILLE</small><h3>Dernières opérations</h3></div><span className="pv-count">{transactions.length}</span></div>
        {transactions.length ? <div className="pv-list">{transactions.slice(0, 8).map((item, index) => (
          <div className="pv-list-row" key={item.id || index}>
            <span className="pv-icon"><i className="ti ti-arrows-exchange" /></span>
            <div><b>{item.description || item.type || 'Opération'}</b><small>{dateLabel(item.createdAt)}</small></div>
            <strong>{money(item.amount ?? 0)}</strong>
          </div>
        ))}</div> : <p className="pv-empty">{serviceErrors.transactions ? serviceErrors.transactions : 'Aucune opération enregistrée.'}</p>}
      </section>
    </div>
  );
}

function Metric({ label, value }) {
  return <article className="pv-metric"><span>{label}</span><b>{value}</b></article>;
}

function ServiceCard({ title, icon, items, error, render }) {
  return <section className="pv-card pv-service">
    <div className="pv-card-head"><div><small>SERVICE CONNECTÉ</small><h3><i className={'ti ' + icon} /> {title}</h3></div><span className={error ? 'pv-health down' : 'pv-health'}>{error ? 'Indisponible' : 'Connecté'}</span></div>
    {error ? <p className="pv-empty">{error}</p> : items.length ? <div className="pv-list">{items.slice(0, 4).map((item, index) => <div className="pv-list-row" key={recordId(item) === '—' ? index : recordId(item)}><span className="pv-dot" /><div>{render(item)}</div></div>)}</div> : <p className="pv-empty">Aucune donnée disponible.</p>}
  </section>;
}
