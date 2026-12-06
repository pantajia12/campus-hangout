"use strict";

const API = "/api/v1/admin/student-verifications";
const $ = (id) => document.getElementById(id);

let accessToken = null;
let applications = [];
let selectedApplication = null;
let imageUrl = null;
let imageRequest = null;
let sessionVersion = 0;
let reviewing = false;

async function request(path, options = {}) {
    const headers = new Headers(options.headers || {});

    if (accessToken) {
        headers.set("Authorization", `Bearer ${accessToken}`);
    }

    const response = await fetch(path, {
        ...options,
        headers,
        cache: "no-store"
    });

    if (!response.ok) {
        const body = await response.json().catch(() => null);

        const error = new Error(
            body?.error?.message ||
            `Request failed (${response.status})`
        );

        error.status = response.status;
        throw error;
    }

    return response;
}

async function requestJson(path, options = {}) {
    const response = await request(path, options);
    const body = await response.json();
    return body.data;
}

$("login-form").addEventListener("submit", async (event) => {
    event.preventDefault();

    $("login-error").textContent = "";

    const button = event.currentTarget
        .querySelector("button[type=submit]");

    button.disabled = true;

    try {
        const data = await requestJson("/api/v1/auth/login", {
            method: "POST",
            headers: {
                "Content-Type": "application/json"
            },
            body: JSON.stringify({
                email: $("email").value.trim(),
                password: $("password").value
            })
        });

        accessToken = data.accessToken;
        sessionVersion++;

        // Confirm administrator access before showing the dashboard.
        await loadApplications();

        $("login-section").hidden = true;
        $("dashboard-section").hidden = false;
        $("logout-button").hidden = false;

    } catch (error) {
        logout();

        $("login-error").textContent =
            error.status === 403
                ? "Administrator access is required."
                : error.message;

    } finally {
        $("password").value = "";
        button.disabled = false;
    }
});

function logout() {
    sessionVersion++;
    accessToken = null;
    applications = [];
    selectedApplication = null;

    if ($("review-dialog").open) {
        $("review-dialog").close();
    }

    clearImage();

    $("verification-list").replaceChildren();
    $("pending-count").textContent = "0";
    $("approved-count").textContent = "0";
    $("rejected-count").textContent = "0";

    $("review-email").textContent = "";
    $("review-status").textContent = "";
    $("review-submitted").textContent = "";
    $("review-reviewed").textContent = "";
    $("previous-reason").textContent = "";
    $("rejection-reason").value = "";
    $("review-error").textContent = "";
    $("dashboard-error").textContent = "";

    $("dashboard-section").hidden = true;
    $("logout-button").hidden = true;
    $("login-section").hidden = false;
}

async function loadApplications() {
    const version = sessionVersion;
    const data = await requestJson(API);

    if (version !== sessionVersion) return;

    applications = data;

    $("pending-count").textContent = applications.filter(
        item => item.status === "PENDING"
    ).length;

    $("approved-count").textContent = applications.filter(
        item => item.status === "APPROVED"
    ).length;

    $("rejected-count").textContent = applications.filter(
        item => item.status === "REJECTED"
    ).length;

    renderApplications();
}

function formatDate(value) {
    if (!value) return "—";

    const date = new Date(value);

    return Number.isNaN(date.getTime())
        ? value
        : date.toLocaleString();
}

function renderApplications() {
    const filter = $("status-filter").value;

    const items = applications.filter(
        item => filter === "ALL" || item.status === filter
    );

    const tbody = $("verification-list");
    tbody.replaceChildren();

    $("empty-message").hidden = items.length !== 0;

    for (const item of items) {
        const row = document.createElement("tr");

        row.insertCell().textContent = item.verificationId;
        row.insertCell().textContent = item.email;

        const status = document.createElement("span");
        status.className = `status ${item.status.toLowerCase()}`;
        status.textContent = item.status;
        row.insertCell().append(status);

        row.insertCell().textContent = formatDate(
            item.submittedAt
        );

        const button = document.createElement("button");
        button.textContent =
            item.status === "PENDING" ? "Review" : "View";

        button.addEventListener("click", () => {
            openReview(item);
        });

        row.insertCell().append(button);
        tbody.append(row);
    }
}

function clearImage() {
    if (imageRequest) {
        imageRequest.abort();
        imageRequest = null;
    }

    if (imageUrl) {
        URL.revokeObjectURL(imageUrl);
        imageUrl = null;
    }

    $("student-image").removeAttribute("src");
    $("student-image").hidden = true;
}

async function openReview(item) {
    clearImage();

    selectedApplication = item;

    $("review-email").textContent = item.email;
    $("review-status").textContent = `Status: ${item.status}`;

    $("review-submitted").textContent =
        `Submitted: ${formatDate(item.submittedAt)}`;

    $("review-reviewed").textContent =
        `Reviewed: ${formatDate(item.reviewedAt)}`;

    $("previous-reason").textContent = item.rejectionReason
        ? `Rejection reason: ${item.rejectionReason}`
        : "";

    $("rejection-reason").value = "";
    $("review-error").textContent = "";

    $("review-actions").hidden = item.status !== "PENDING";

    $("image-message").hidden = false;
    $("image-message").textContent = "Loading image...";

    $("review-dialog").showModal();

    const controller = new AbortController();
    imageRequest = controller;

    try {
        const response = await request(
            `${API}/${item.verificationId}/image`,
            { signal: controller.signal }
        );

        const blob = await response.blob();

        if (
            controller.signal.aborted ||
            selectedApplication !== item ||
            !$("review-dialog").open
        ) return;

        imageUrl = URL.createObjectURL(blob);

        $("student-image").src = imageUrl;
        $("student-image").hidden = false;
        $("image-message").hidden = true;

    } catch (error) {
        if (error.name === "AbortError") return;

        if (error.status === 401 || error.status === 403) {
            logout();
            $("login-error").textContent =
                "Session expired or access denied.";
            return;
        }

        $("image-message").textContent =
            "Unable to load the student ID image.";
    }
}

async function reviewApplication(action) {
    if (!selectedApplication || reviewing) return;

    const reason = $("rejection-reason").value.trim();

    if (action === "reject" && !reason) {
        $("review-error").textContent =
            "Please enter a rejection reason.";
        return;
    }

    if (!confirm(`Are you sure you want to ${action} this application?`)) {
        return;
    }

    const item = selectedApplication;
    const version = sessionVersion;

    reviewing = true;

    $("approve-button").disabled = true;
    $("reject-button").disabled = true;
    $("close-dialog").disabled = true;
    $("review-error").textContent = "";

    try {
        const options = { method: "POST" };

        if (action === "reject") {
            options.headers = {
                "Content-Type": "application/json"
            };

            options.body = JSON.stringify({ reason });
        }

        await requestJson(
            `${API}/${item.verificationId}/${action}`,
            options
        );

        if (version !== sessionVersion) return;

        $("review-dialog").close();
        await refreshApplications();

    } catch (error) {
        if (version !== sessionVersion) return;

        if (error.status === 401 || error.status === 403) {
            logout();
            $("login-error").textContent =
                "Session expired or access denied.";
        } else {
            $("review-error").textContent = error.message;
        }

    } finally {
        reviewing = false;

        $("approve-button").disabled = false;
        $("reject-button").disabled = false;
        $("close-dialog").disabled = false;
    }
}

async function refreshApplications() {
    $("dashboard-error").textContent = "";

    try {
        await loadApplications();
    } catch (error) {
        if (error.status === 401 || error.status === 403) {
            logout();
            $("login-error").textContent =
                "Session expired or access denied.";
        } else {
            $("dashboard-error").textContent = error.message;
        }
    }
}

$("logout-button").addEventListener("click", logout);

$("status-filter").addEventListener(
    "change", renderApplications
);

$("refresh-button").addEventListener(
    "click", refreshApplications
);

$("close-dialog").addEventListener("click", () => {
    $("review-dialog").close();
});

$("review-dialog").addEventListener("cancel", (event) => {
    if (reviewing) event.preventDefault();
});

$("review-dialog").addEventListener("close", () => {
    clearImage();
    selectedApplication = null;
});

$("approve-button").addEventListener("click", () => {
    reviewApplication("approve");
});

$("reject-button").addEventListener("click", () => {
    reviewApplication("reject");
});
