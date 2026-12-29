(() => {
  "use strict";

  const byId = (id) => document.getElementById(id);

  // Les appels interservices passent par la même origine que la page, via Gateway.
  if (location.port === "8083") {
    const url = new URL(location.href);
    url.port = "8888";
    url.pathname = "/paiement/index.html";
    location.replace(url);
    return;
  }

  const accounts = new Map();
  for (let n = 1; n <= 5; n++) accounts.set(String(n), `Passager ${n}`);
  for (let n = 1; n <= 4; n++) {
    const id = [8, 4, 4, 4, 12].map((size) => String(n).repeat(size)).join("-");
    accounts.set(id, `Conducteur ${n}`);
  }
  accounts.set("demo-passenger-1", "Passager démo");
  for (const [id, label] of accounts) byId("user-id").add(new Option(label, id));
  const saved = sessionStorage.getItem("roadmates.owner");
  const owner = accounts.has(saved) ? saved : "1";
  const passenger = /^\d+$/.test(owner);
  const state = {
    owner,
    wallet: undefined,
    transactions: [],
    payments: [],
    bookings: [],
    rides: [],
    filter: "all",
    expanded: false,
    toastTimer: 0,
  };
  const number = (value) =>
    new Intl.NumberFormat("fr-TN", { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(
      Number(value) || 0,
    );
  const money = (value) => `${number(value)} TND`;
  const date = (value) => {
    const parsed = new Date(value);
    return Number.isNaN(parsed.getTime())
      ? "—"
      : new Intl.DateTimeFormat("fr-TN", { day: "2-digit", month: "short", year: "numeric" }).format(parsed);
  };
  const esc = (value) => String(value || "").trim();
  const labelForType = (type) =>
    ({
      TOPUP: "Recharge portefeuille",
      PAYMENT: "Paiement de réservation",
      REFUND: "Remboursement",
      PAYOUT: "Versement trajet",
      REWARD_CREDIT: "Récompense fidélité",
      CREDIT: "Crédit portefeuille",
      PLATFORM_FEE: "Frais de plateforme",
    })[type] || "Opération portefeuille";
  const describe = (tx) => esc(tx.description) || labelForType(tx.type);
  const api = async (path, options = {}) => {
    const headers = {
      Accept: "application/json",
      ...(options.body ? { "Content-Type": "application/json" } : {}),
    };
    if (path.startsWith("/paiement/")) headers["X-User-Id"] = state.owner;
    const response = await fetch(path, { ...options, headers, cache: "no-store" });
    if (!response.ok) {
      const errorData = await response.json().catch(() => ({}));
      const error = new Error(
        errorData.message || errorData.detail || "Service indisponible (" + response.status + ").",
      );
      error.status = response.status;
      throw error;
    }
    if (response.status === 204) return null;
    return response.json();
  };
  const notify = (message, kind = "success") => {
    const toast = byId("toast");
    byId("toast-message").textContent = message;
    toast.classList.toggle("error", kind === "error");
    toast.hidden = false;
    window.clearTimeout(state.toastTimer);
    state.toastTimer = window.setTimeout(() => {
      toast.hidden = true;
    }, 6500);
  };
  const openDialog = (id) => {
    const dialog = byId(id);
    if (!dialog.open) dialog.showModal();
  };
  const closeDialog = (dialog) => {
    if (dialog.open) dialog.close();
  };
  const showError = (error) => {
    const message = error.message || "L’opération n’a pas pu aboutir.";
    const dialog = document.querySelector("dialog[open]");
    if (!dialog) return notify(message, "error");
    let alert = dialog.querySelector('[role="alert"]');
    if (!alert) {
      alert = document.createElement("p");
      alert.setAttribute("role", "alert");
      dialog.querySelector(".modal-submit").before(alert);
    }
    alert.textContent = message;
  };
  const loadingHistory = () => {
    const box = byId("transaction-list");
    box.replaceChildren();
    const empty = document.createElement("div");
    empty.className = "empty-state";
    empty.innerHTML =
      '<span class="empty-icon"><svg><use href="#i-clock"></use></svg></span><strong>Chargement de votre activité…</strong>';
    box.append(empty);
  };
  const renderHistory = () => {
    const box = byId("transaction-list");
    box.replaceChildren();
    const items = [...state.transactions]
      .filter(
        (tx) =>
          state.filter === "all" ||
          tx.type === state.filter ||
          (state.filter === "CREDIT" && tx.type === "TOPUP"),
      )
      .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
    byId("all-count").textContent = String(state.transactions.length);
    byId("transaction-count").innerHTML =
      `${state.transactions.length} <span>${state.transactions.length === 1 ? "opération" : "opérations"}</span>`;
    const topups = state.transactions.filter((tx) => ["CREDIT", "TOPUP"].includes(tx.type));
    const refunds = state.transactions.filter((tx) => tx.type === "REFUND");
    byId("topup-count").innerHTML =
      `${topups.length} <span>${topups.length === 1 ? "crédit" : "crédits"}</span>`;
    byId("refund-total").innerHTML =
      `${number(refunds.reduce((sum, tx) => sum + Number(tx.amount || 0), 0))} <span>TND</span>`;
    if (!items.length) {
      const empty = document.createElement("div");
      empty.className = "empty-state";
      const icon = document.createElement("span");
      icon.className = "empty-icon";
      icon.innerHTML = '<svg><use href="#i-clock"></use></svg>';
      const text = document.createElement("strong");
      text.textContent = state.transactions.length
        ? "Aucune opération pour ce filtre."
        : "Vos transactions apparaîtront ici.";
      empty.append(icon, text);
      box.append(empty);
      byId("history-footer").hidden = true;
      return;
    }
    const shown = state.expanded ? items : items.slice(0, 5);
    for (const tx of shown) {
      const row = document.createElement("div");
      row.className = "transaction-row";
      const info = document.createElement("div");
      info.className = "transaction-info";
      const badge = document.createElement("span");
      badge.className = `transaction-kind-icon kind-${String(tx.type || "").toLowerCase()}`;
      const icons = {
        TOPUP: "i-plus",
        PAYMENT: "i-ticket",
        REFUND: "i-refresh",
        PAYOUT: "i-arrow",
        REWARD_CREDIT: "i-gift",
        CREDIT: "i-plus",
        PLATFORM_FEE: "i-card",
      };
      badge.innerHTML = `<svg><use href="#${icons[tx.type] || "i-card"}"></use></svg>`;
      const textWrap = document.createElement("span");
      const title = document.createElement("strong");
      title.textContent = labelForType(tx.type);
      const caption = document.createElement("small");
      caption.textContent = describe(tx);
      textWrap.append(title, caption);
      info.append(badge, textWrap);
      const day = document.createElement("span");
      day.className = "transaction-date";
      day.textContent = date(tx.createdAt);
      const amount = document.createElement("span");
      const value = Number(tx.amount || 0);
      amount.className = `transaction-amount ${["TOPUP", "REFUND", "PAYOUT", "REWARD_CREDIT", "CREDIT"].includes(tx.type) ? "positive" : "negative"}`;
      amount.textContent = `${["TOPUP", "REFUND", "PAYOUT", "REWARD_CREDIT", "CREDIT"].includes(tx.type) ? "+" : "−"}${money(Math.abs(value))}`;
      const status = document.createElement("span");
      status.className = "status-pill";
      const payment = state.payments.find((item) => item.id === tx.paymentId);
      status.textContent = payment ? paymentLabel(payment.status) : "Enregistrée";
      row.append(info, day, amount, status);
      box.append(row);
    }
    const footer = byId("history-footer");
    if (items.length > 5) {
      footer.hidden = false;
      footer.replaceChildren();
      const more = document.createElement("button");
      more.type = "button";
      more.textContent = state.expanded
        ? "Réduire l’historique"
        : `Afficher les ${items.length - 5} autres opérations`;
      more.addEventListener("click", () => {
        state.expanded = !state.expanded;
        renderHistory();
      });
      footer.append(more);
    } else footer.hidden = true;
  };
  const setAccount = () => {
    const initials = state.owner ? state.owner.trim().slice(0, 1).toLocaleUpperCase("fr-TN") : "V";
    byId("account-avatar").textContent = initials || "V";
    byId("wallet-avatar").textContent = initials || "V";
    byId("account-label").textContent = state.owner ? accounts.get(owner) : "Mon compte";
    byId("account-subtitle").textContent = state.owner ? "Votre espace personnel" : "Choisir un compte";
    byId("wallet-owner").textContent = accounts.get(owner);
    byId("wallet-balance").innerHTML = state.wallet
      ? `${number(state.wallet.balance)} <span>TND</span>`
      : "•••••• <span>TND</span>";
    byId("header-wallet-balance").textContent = state.wallet ? money(state.wallet.balance) : "— TND";
    byId("wallet-status").textContent = state.wallet
      ? "Prêt pour voyager"
      : state.wallet === null
        ? "À configurer"
        : "Solde indisponible";
    byId("create-wallet-card").hidden = state.wallet !== null;
  };
  const renderNotifications = (notifications) => {
    const box = byId("notification-list");
    box.replaceChildren();
    if (!notifications.length) {
      const empty = document.createElement("div");
      empty.className = "notification-empty";
      empty.textContent = "Aucune alerte pour ce voyageur.";
      box.append(empty);
      return;
    }
    for (const item of [...notifications].sort(
      (a, b) => new Date(b.createdAt || 0) - new Date(a.createdAt || 0),
    )) {
      const row = document.createElement("article");
      row.className = `notification-row${item.read ? " is-read" : " is-unread"}`;
      const mark = document.createElement("span");
      mark.className = "notification-mark";
      mark.setAttribute("aria-hidden", "true");
      mark.textContent = item.read ? "✓" : "•";
      const copy = document.createElement("div");
      copy.className = "notification-copy";
      const title = document.createElement("strong");
      title.textContent = item.title || "Notification RoadMates";
      const content = document.createElement("p");
      content.textContent = item.content || "Aucun détail fourni.";
      const meta = document.createElement("small");
      meta.textContent = `${item.type || "ALERTE"} · ${date(item.createdAt)} · ${item.read ? "Lue" : "Non lue"}`;
      copy.append(title, content, meta);
      row.append(mark, copy);
      const id = item.id || item._id;
      if (!item.read && id) {
        const readButton = document.createElement("button");
        readButton.type = "button";
        readButton.className = "notification-read";
        readButton.textContent = "Marquer comme lue";
        readButton.addEventListener("click", async () => {
          readButton.disabled = true;
          try {
            await api(`/notification/api/notifications/${encodeURIComponent(id)}/read`, { method: "PATCH" });
            await loadNotifications();
          } catch (error) {
            showError(error);
            readButton.disabled = false;
          }
        });
        row.append(readButton);
      }
      box.append(row);
    }
  };
  const loadNotifications = async () => {
    const health = byId("notification-health");
    health.className = "integration-status pending";
    health.innerHTML = "<i></i> Vérification…";
    try {
      const notifications = await api(
        `/notification/api/notifications/user/${encodeURIComponent(state.owner)}`,
      );
      health.className = "integration-status online";
      health.innerHTML = "<i></i> En ligne";
      renderNotifications(Array.isArray(notifications) ? notifications : []);
    } catch (error) {
      health.className = "integration-status offline";
      health.innerHTML = "<i></i> Notification indisponible";
      const empty = document.createElement("div");
      empty.className = "notification-empty notification-error";
      empty.textContent = error.message;
      byId("notification-list").replaceChildren(empty);
    }
  };
  const setDataStatus = (id, online, label) => {
    const status = byId(id);
    status.className = `integration-status ${online ? "online" : "offline"}`;
    status.innerHTML = `<i></i> ${label}`;
  };
  const renderServiceRows = (id, items, makeRow, emptyText, errorText = "") => {
    const box = byId(id);
    box.replaceChildren();
    if (errorText) {
      const empty = document.createElement("div");
      empty.className = "notification-empty notification-error";
      empty.textContent = errorText;
      box.append(empty);
      return;
    }
    if (!items.length) {
      const empty = document.createElement("div");
      empty.className = "notification-empty";
      empty.textContent = emptyText;
      box.append(empty);
      return;
    }
    for (const item of items) box.append(makeRow(item));
  };
  const serviceRecord = (titleText, detailText, badgeText = "") => {
    const row = document.createElement("article");
    row.className = "service-record";
    const copy = document.createElement("div");
    const title = document.createElement("strong");
    title.textContent = titleText;
    const detail = document.createElement("small");
    detail.textContent = detailText;
    copy.append(title, detail);
    row.append(copy);
    if (badgeText) {
      const badge = document.createElement("span");
      badge.className = "service-record-badge";
      badge.textContent = badgeText;
      row.append(badge);
    }
    return row;
  };
  const serviceFailure = (result) => (result.status === "rejected" ? result.reason.message : "");
  const serviceValue = (result) => (result.status === "fulfilled" ? result.value : null);

  const paymentLabel = (status) =>
    ({
      HELD: "Protégé",
      RELEASED: "Versé",
      REFUNDED: "Remboursé",
      PARTIALLY_REFUNDED: "Remboursé en partie",
      FAILED: "Refusé",
      COMPLETED: "Payé",
    })[status] || status;
  const rideId = (booking) => booking.ride?.trajetId ?? booking.ride?.id;
  const rideOf = (booking) => state.rides.find((r) => r.id === rideId(booking));
  const paymentOf = (booking) =>
    state.payments.find((p) => p.bookingId === booking.id && p.status !== "FAILED");
  const route = (ride) => `${ride.fromCity} → ${ride.toCity}`;
  const titleOf = (booking) => `Nº ${booking.id} · ${booking.ride?.departure} → ${booking.ride?.arrival}`;
  const pending = (booking) => booking.status === "EN_ATTENTE" && new Date(booking.expiresAt) > new Date();
  const refundable = (booking) =>
    booking.status === "CONFIRMEE" &&
    paymentOf(booking)?.status === "HELD" &&
    ["OPEN", "FULL"].includes(rideOf(booking)?.status);

  // Renouveler les actions à l'expiration des places, sans changer le choix d'un formulaire ouvert.
  let expiryTimer;
  function watchExpiry() {
    window.clearTimeout(expiryTimer);
    const deadlines = state.bookings.filter(pending).map((b) => Date.parse(b.expiresAt));
    if (!deadlines.length) return;
    expiryTimer = window.setTimeout(
      () => {
        const dialog = document.querySelector("dialog[open]");
        if (!dialog) return refresh();
        dialog.addEventListener("close", refresh, { once: true });
        if (dialog.id === "escrow-dialog") {
          const booking = state.bookings.find((b) => String(b.id) === byId("booking-id").value);
          if (booking && !pending(booking)) {
            showError(new Error("Cette réservation a expiré. Fermez la fenêtre pour réserver à nouveau."));
          }
        }
      },
      Math.max(0, Math.min(...deadlines) - Date.now() + 100),
    );
  }

  function populate(id, options, emptyText) {
    const select = byId(id);
    select.replaceChildren(...options);
    if (!options.length) select.add(new Option(emptyText, ""));
    select.disabled = !options.length;
    select.form.querySelector(".modal-submit").disabled = !options.length;
  }

  function updateStops() {
    const booking = state.bookings.find((b) => String(b.id) === byId("booking-id").value);
    const select = byId("stop-city");
    select.replaceChildren();
    const ride = booking && rideOf(booking);
    if (!ride) return;
    select.add(new Option(`${ride.toCity} · ${money(ride.pricePerSeat)}`, ""));
    for (const stop of ride.stops || []) {
      if (stop.priceFromStart > 0)
        select.add(new Option(`${stop.city} · ${money(stop.priceFromStart)}`, stop.city));
    }
  }
  byId("booking-id").addEventListener("change", updateStops);

  function showBooking(id, cancel = false) {
    byId(cancel ? "cancel-booking-id" : "booking-id").value = id;
    if (!cancel) updateStops();
    openDialog(cancel ? "cancel-dialog" : "escrow-dialog");
  }

  function rowAction(row, text, callback) {
    const button = document.createElement("button");
    button.className = "button row-action";
    button.type = "button";
    button.textContent = text;
    button.addEventListener("click", callback);
    row.append(button);
    return row;
  }

  let selectedRide;
  function offerSeat(ride) {
    selectedRide = ride;
    byId("reserve-route").textContent = route(ride);
    byId("reserve-info").textContent =
      `${date(ride.departureDatetime)} · ${money(ride.pricePerSeat)} par place · ${accounts.get(owner)}`;
    const seats = byId("seats");
    seats.replaceChildren();
    const limit = Math.min(4, ride.seatsAvailable ?? ride.seatsTotal);
    for (let n = 1; n <= limit; n++) seats.add(new Option(`${n} · ${money(n * ride.pricePerSeat)}`, n));
    openDialog("reserve-dialog");
  }

  function renderRide(ride) {
    const labels = {
      OPEN: "Ouvert",
      FULL: "Complet",
      STARTED: "En cours",
      COMPLETED: "Terminé",
      CANCELLED: "Annulé",
      SUSPENDED: "Suspendu",
    };
    const time = new Date(ride.departureDatetime).toLocaleTimeString("fr-FR", {
      hour: "2-digit",
      minute: "2-digit",
    });
    const row = serviceRecord(
      route(ride),
      `Nº ${ride.id} · ${date(ride.departureDatetime)} à ${time} · ${money(ride.pricePerSeat)} / place`,
      labels[ride.status],
    );
    const active = state.bookings.find(
      (b) => rideId(b) === ride.id && (pending(b) || b.status === "CONFIRMEE"),
    );
    if (active && pending(active)) return rowAction(row, "Payer", () => showBooking(active.id));
    if (
      passenger &&
      !active &&
      ride.status === "OPEN" &&
      ride.pricePerSeat > 0 &&
      (ride.seatsAvailable ?? ride.seatsTotal) > 0 &&
      new Date(ride.departureDatetime).getTime() > Date.now() + 2 * 3600000
    ) {
      return rowAction(row, "Réserver", () => offerSeat(ride));
    }
    return row;
  }

  function renderBooking(booking) {
    const payment = paymentOf(booking);
    const label = {
      CONFIRMEE: "Confirmée",
      TERMINEE: "Terminée",
      ANNULEE: "Annulée",
      EXPIREE: "Expirée",
      EN_ATTENTE: "À payer",
    };
    const expires = pending(booking)
      ? " · avant " + new Date(booking.expiresAt).toLocaleTimeString("fr-FR")
      : "";
    const badge =
      booking.status === "EN_ATTENTE" && !pending(booking)
        ? "Expirée"
        : payment
          ? paymentLabel(payment.status)
          : label[booking.status] || booking.status;
    const amount = payment?.amount ?? booking.seats * (booking.unitPrice ?? booking.ride?.price);
    const row = serviceRecord(
      titleOf(booking),
      `${booking.seats} place(s) · ${money(amount)}${expires}`,
      badge,
    );
    if (pending(booking) && rideOf(booking)) return rowAction(row, "Payer", () => showBooking(booking.id));
    if (refundable(booking)) return rowAction(row, "Rembourser", () => showBooking(booking.id, true));
    return row;
  }

  function renderTravel(ridesResult, bookingsResult, rewards) {
    const rides = serviceValue(ridesResult);
    const bookings = serviceValue(bookingsResult);
    state.rides = (rides || []).sort(
      (a, b) =>
        Number(b.status === "OPEN") - Number(a.status === "OPEN") ||
        new Date(a.departureDatetime) - new Date(b.departureDatetime),
    );
    state.bookings = (bookings || []).sort((a, b) => b.id - a.id);
    watchExpiry();
    setDataStatus("trajets-data-status", !!rides, rides ? `${rides.length} trajets` : "Indisponible");
    setDataStatus("reservations-data-status", !!bookings, bookings ? accounts.get(owner) : "Indisponible");
    renderServiceRows(
      "trajets-data",
      state.rides,
      renderRide,
      "Aucun trajet disponible.",
      serviceFailure(ridesResult),
    );
    renderServiceRows(
      "reservations-data",
      state.bookings,
      renderBooking,
      passenger ? "Choisissez un trajet puis cliquez sur Réserver." : "Choisissez un passager pour réserver.",
      serviceFailure(bookingsResult),
    );
    populate(
      "booking-id",
      state.bookings
        .filter((b) => pending(b) && rideOf(b))
        .map((b) => new Option(`${titleOf(b)} · ${b.seats} place(s)`, b.id)),
      "Réservez d’abord une place dans Trajets",
    );
    updateStops();
    populate(
      "cancel-booking-id",
      state.bookings
        .filter(refundable)
        .map((b) => new Option(`${titleOf(b)} · ${money(paymentOf(b).amount)}`, b.id)),
      "Aucun paiement protégé à rembourser",
    );
    populate(
      "settlement-ride-id",
      state.rides
        .filter(
          (r) =>
            r.status === "COMPLETED" &&
            (r.driverId === owner || state.payments.some((p) => p.rideId === r.id && p.status === "HELD")),
        )
        .map((r) => new Option(`Nº ${r.id} · ${route(r)}`, r.id)),
      "Aucun trajet terminé à régler",
    );
    populate(
      "reward-id",
      (rewards || []).map((r) => new Option(`${r.name} · ${r.pointsCost} points`, r.id)),
      "Aucune récompense disponible",
    );
  }
  const loadServiceData = async () => {
    const accountUrl = "/fidelite/api/loyalty/accounts/user/" + encodeURIComponent(owner);
    const results = await Promise.allSettled([
      api("/trajets/api/rides"),
      passenger ? api("/reservation/bookings/passenger/" + owner) : Promise.resolve([]),
      api("/avis/reviews"),
      api("/avis/trust-scores"),
      api("/incidents/incidents"),
      api(accountUrl),
      api(accountUrl + "/history"),
      api("/fidelite/api/loyalty/rewards/active"),
    ]);
    const [
      ridesResult,
      reservationsResult,
      reviewsResult,
      scoresResult,
      incidentsResult,
      accountResult,
      historyResult,
      rewardsResult,
    ] = results;
    const reviews = serviceValue(reviewsResult);
    const scores = serviceValue(scoresResult);
    const incidents = serviceValue(incidentsResult);
    const history = serviceValue(historyResult);
    const rewards = serviceValue(rewardsResult);

    renderTravel(ridesResult, reservationsResult, rewards);
    const avisOnline = Boolean(reviews) && Boolean(scores);
    setDataStatus(
      "avis-data-status",
      avisOnline,
      avisOnline ? `En ligne · ${reviews.length} avis` : "Indisponible",
    );
    renderServiceRows(
      "avis-scores",
      Array.isArray(scores) ? scores.slice(0, 3) : [],
      (score) =>
        serviceRecord(
          accounts.get(score.userId) || `Voyageur ${String(score.userId).slice(0, 8)}`,
          `${Number(score.averageRating || 0).toFixed(1)} / 5 · ${score.reviewCount || 0} avis · score ${Number(score.score || 0).toFixed(1)}`,
          "Confiance",
        ),
      "Aucun score de confiance.",
      serviceFailure(scoresResult),
    );
    renderServiceRows(
      "avis-data",
      Array.isArray(reviews) ? reviews.slice(0, 5) : [],
      (review) =>
        serviceRecord(
          `${review.rating || 0} / 5 · trajet #${review.rideId || "—"}`,
          `${review.comment || "Avis sans commentaire"} · ${date(review.createdAt)}`,
          "Avis",
        ),
      "Aucun avis enregistré.",
      serviceFailure(reviewsResult),
    );

    setDataStatus(
      "incidents-data-status",
      Boolean(incidents),
      incidents ? `En ligne · ${incidents.length}` : "Indisponible",
    );
    renderServiceRows(
      "incidents-data",
      Array.isArray(incidents) ? incidents.slice(0, 5) : [],
      (incident) =>
        serviceRecord(
          `${incident.type || "Incident"} · trajet #${incident.tripId ?? "—"}`,
          `${incident.description || "Sans description"} · ${date(incident.createdAt)}`,
          `${incident.severity || "—"} · ${incident.status || "—"}`,
        ),
      "Aucun incident signalé.",
      serviceFailure(incidentsResult),
    );

    const loyaltyOnline = Boolean(rewards);
    setDataStatus("fidelite-data-status", loyaltyOnline, loyaltyOnline ? "En ligne" : "Indisponible");
    const accountBox = byId("fidelite-account");
    accountBox.replaceChildren();
    const createAccount = byId("create-loyalty-account");
    createAccount.hidden = true;
    if (!state.owner) {
      accountBox.textContent = "Choisissez un voyageur pour voir ses points.";
    } else if (accountResult.status === "fulfilled" && accountResult.value) {
      const account = accountResult.value;
      accountBox.append(
        serviceRecord(
          `${account.pointsBalance ?? 0} points · niveau ${account.level || "BRONZE"}`,
          `Compte ${account.userId || state.owner}`,
          "Fidélité",
        ),
      );
    } else if (accountResult.status === "rejected" && accountResult.reason.status === 404 && loyaltyOnline) {
      accountBox.textContent = `Aucun compte fidélité pour ${state.owner}.`;
      createAccount.hidden = false;
    } else {
      accountBox.textContent = loyaltyOnline
        ? "Le compte fidélité n’a pas pu être chargé."
        : "Service Fidélité indisponible.";
    }
    renderServiceRows(
      "fidelite-history",
      Array.isArray(history) ? history.slice(0, 4) : [],
      (transaction) =>
        serviceRecord(
          `${transaction.points > 0 ? "+" : ""}${transaction.points || 0} points`,
          `${transaction.type || "Opération"} · trajet #${transaction.rideId || "—"} · ${date(transaction.createdAt)}`,
          "Points",
        ),
      state.owner ? "Aucun mouvement de points." : "Sélectionnez un voyageur.",
      historyResult.reason?.status === 404 ? "" : serviceFailure(historyResult),
    );
    renderServiceRows(
      "fidelite-rewards",
      Array.isArray(rewards) ? rewards.slice(0, 4) : [],
      (reward) =>
        serviceRecord(
          reward.name || "Récompense",
          `${reward.pointsCost || 0} points · crédit ${money(reward.creditAmountDT)}`,
          reward.active ? "Disponible" : "Inactive",
        ),
      "Aucune récompense disponible.",
      serviceFailure(rewardsResult),
    );
  };

  const refresh = async () => {
    const refreshButton = byId("refresh-button");
    if (refreshButton.disabled) return;
    refreshButton.disabled = true;
    byId("refresh-service-data").disabled = true;
    try {
      loadingHistory();
      const [walletResult, paymentsResult, historyResult] = await Promise.allSettled([
        api("/paiement/wallets/me"),
        api("/paiement/payments"),
        api("/paiement/transactions"),
      ]);
      state.wallet =
        walletResult.status === "fulfilled"
          ? walletResult.value
          : walletResult.reason.status === 404
            ? null
            : undefined;
      if (state.wallet === undefined) showError(walletResult.reason);
      if (paymentsResult.status === "rejected") showError(paymentsResult.reason);
      if (historyResult.status === "rejected") showError(historyResult.reason);
      state.transactions = serviceValue(historyResult) || [];
      state.payments = serviceValue(paymentsResult) || [];
      const held = state.payments.filter((payment) => payment.status === "HELD");
      const heldTotal = held.reduce((sum, payment) => sum + Number(payment.amount || 0), 0);
      byId("held-amount").innerHTML = `${number(heldTotal)} <span>TND</span>`;
      byId("held-caption").textContent =
        `${held.length} paiement${held.length === 1 ? "" : "s"} protégé${held.length === 1 ? "" : "s"} jusqu’à la fin du trajet`;
      setAccount();
      renderHistory();

      await Promise.all([loadNotifications(), loadServiceData()]);
    } catch (error) {
      showError(error);
    } finally {
      refreshButton.disabled = false;
      byId("refresh-service-data").disabled = false;
    }
  };
  const submit = (form, task, successMessage) =>
    form.addEventListener("submit", async (event) => {
      event.preventDefault();
      if (byId("refresh-button").disabled)
        return showError(new Error("Actualisation en cours, réessayez dans un instant."));
      if (
        form.id === "escrow-form" &&
        !state.bookings.some((b) => String(b.id) === byId("booking-id").value && pending(b))
      ) {
        return showError(new Error("Cette réservation a expiré. Fermez la fenêtre pour réserver à nouveau."));
      }
      const button = form.querySelector("button[type=submit]");
      button.disabled = true;
      const original = button.innerHTML;
      button.textContent = "Traitement en cours…";
      try {
        const result = await task();
        closeDialog(form.closest("dialog"));
        form.reset();
        notify(typeof successMessage === "function" ? successMessage(result) : successMessage);
        await refresh();
        if (form.id === "reserve-form" && state.bookings.some((b) => b.id === result.id && pending(b)))
          showBooking(result.id);
      } catch (error) {
        showError(error);
      } finally {
        button.disabled = Boolean(form.querySelector("select:disabled"));
        button.innerHTML = original;
      }
    });

  byId("account-button").addEventListener("click", () => {
    byId("user-id").value = state.owner;
    openDialog("identity-dialog");
  });

  byId("identity-form").addEventListener("submit", (event) => {
    event.preventDefault();
    sessionStorage.setItem("roadmates.owner", byId("user-id").value);
    location.reload();
  });
  for (const dialog of document.querySelectorAll("dialog")) {
    dialog.addEventListener("close", () => dialog.querySelector('[role="alert"]')?.remove());
  }
  submit(
    byId("reserve-form"),
    () => {
      const params = new URLSearchParams({
        rideId: selectedRide.id,
        passengerId: owner,
        seats: byId("seats").value,
      });
      return api("/reservation/bookings?" + params, { method: "POST" });
    },
    "Place réservée. Confirmez le paiement dans les 15 minutes.",
  );
  byId("refresh-button").addEventListener("click", refresh);
  document.querySelectorAll("[data-dialog]").forEach((button) =>
    button.addEventListener("click", () => {
      if (byId("refresh-button").disabled) return;
      if (button.dataset.dialog === "escrow-dialog") {
        if (!state.bookings.some(pending)) {
          location.hash = "data-trajets";
          notify("Choisissez un trajet et réservez une place avant de payer.");
          return;
        }
        updateStops();
      }
      if (button.dataset.dialog === "deposit-dialog" && !state.wallet) {
        notify("Créez d’abord votre portefeuille pour pouvoir le recharger.", "error");
        return;
      }
      openDialog(button.dataset.dialog);
    }),
  );
  byId("create-wallet-card").addEventListener("click", async () => {
    if (!state.owner) return openDialog("identity-dialog");
    try {
      await api("/paiement/wallets", {
        method: "POST",
        body: JSON.stringify({ ownerId: state.owner, initialBalance: 0 }),
      });
      notify("Votre portefeuille est prêt.");
      await refresh();
    } catch (error) {
      showError(error);
    }
  });
  submit(
    byId("deposit-form"),
    () =>
      api("/paiement/wallets/me/deposit", {
        method: "POST",
        body: JSON.stringify({
          amount: Number(byId("deposit-amount").value),
          description: esc(byId("deposit-description").value) || "Recharge du portefeuille",
        }),
      }),
    (result) => `Portefeuille crédité. Nouveau solde ${money(result.balance)}.`,
  );
  submit(
    byId("escrow-form"),
    () =>
      api(`/paiement/payments/bookings/${encodeURIComponent(byId("booking-id").value)}/escrow`, {
        method: "POST",
        body: JSON.stringify({ stopCity: esc(byId("stop-city").value) || null }),
      }),
    (result) =>
      `Réservation ${result.bookingId} confirmée. ${money(result.finalAmountCharged)} bloqués en paiement protégé.`,
  );
  submit(
    byId("cancel-form"),
    () =>
      api(
        `/paiement/payments/bookings/${encodeURIComponent(byId("cancel-booking-id").value)}/cancel-refund`,
        {
          method: "POST",
          body: JSON.stringify({
            cancelledByDriver: false,
            reason: esc(byId("cancel-reason").value) || "Annulation demandée par le voyageur",
          }),
        },
      ),
    (result) =>
      `Remboursement calculé à ${result.refundPercentage} %. ${money(result.refundedToPassenger)} restitués. ${result.policyApplied}.`,
  );
  submit(
    byId("reward-form"),
    () =>
      api(`/paiement/wallets/me/redeem-reward/${encodeURIComponent(esc(byId("reward-id").value))}`, {
        method: "POST",
      }),
    (result) =>
      `Récompense « ${result.rewardName} » convertie. ${money(result.creditedAmount)} ajoutés au portefeuille.`,
  );
  submit(
    byId("settlement-form"),
    () =>
      api(`/paiement/payments/rides/${encodeURIComponent(byId("settlement-ride-id").value)}/settle`, {
        method: "POST",
      }),
    (result) =>
      `Trajet ${result.rideId} : ${result.paymentsSettledCount} paiement(s) réglé(s), ${money(result.totalNetPayoutToDriver)} versés au conducteur. Notification ${result.notificationSent ? "envoyée." : "non envoyée."}`,
  );
  document
    .querySelectorAll("[data-close]")
    .forEach((button) => button.addEventListener("click", () => closeDialog(button.closest("dialog"))));
  document.querySelectorAll(".modal-dialog").forEach((dialog) =>
    dialog.addEventListener("click", (event) => {
      if (event.target === dialog) closeDialog(dialog);
    }),
  );
  document.querySelectorAll(".filter-chip").forEach((button) =>
    button.addEventListener("click", () => {
      state.filter = button.dataset.filter;
      document
        .querySelectorAll(".filter-chip")
        .forEach((chip) => chip.classList.toggle("selected", chip === button));
      renderHistory();
    }),
  );
  byId("view-all").addEventListener("click", (event) => {
    event.preventDefault();
    state.expanded = true;
    state.filter = "all";
    document
      .querySelectorAll(".filter-chip")
      .forEach((chip) => chip.classList.toggle("selected", chip.dataset.filter === "all"));
    renderHistory();
  });
  byId("notification-refresh").addEventListener("click", loadNotifications);
  byId("refresh-service-data").addEventListener("click", refresh);
  byId("create-loyalty-account").addEventListener("click", async (event) => {
    if (!state.owner) {
      openDialog("identity-dialog");
      return;
    }
    const button = event.currentTarget;
    button.disabled = true;
    try {
      await api(`/fidelite/api/loyalty/accounts?userId=${encodeURIComponent(state.owner)}`, {
        method: "POST",
      });
      notify("Compte fidélité créé.");
      await loadServiceData();
    } catch (error) {
      showError(error);
    } finally {
      button.disabled = false;
    }
  });
  byId("toast-close").addEventListener("click", () => {
    byId("toast").hidden = true;
    window.clearTimeout(state.toastTimer);
  });

  function highlightSection() {
    for (const link of document.querySelectorAll(".nav-link")) {
      const active = link.hash === (location.hash || "#accueil");
      link.classList.toggle("active", active);
      if (active) link.setAttribute("aria-current", "location");
      else link.removeAttribute("aria-current");
    }
  }
  window.addEventListener("hashchange", highlightSection);
  window.addEventListener("focus", () => {
    if (!document.querySelector("dialog[open]")) refresh();
  });
  highlightSection();
  setAccount();
  refresh();
})();
