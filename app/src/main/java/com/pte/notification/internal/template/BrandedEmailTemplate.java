package com.pte.notification.internal.template;

import com.pte.identity.PasswordResetEmailRequestedEvent.Link;

import java.util.List;

import static com.pte.notification.internal.template.EmailHeaders.singleLine;
import static com.pte.notification.internal.template.EmailLayout.BODY;
import static com.pte.notification.internal.template.EmailLayout.BRAND;
import static com.pte.notification.internal.template.EmailLayout.MUTED;
import static com.pte.notification.internal.template.EmailLayout.accountLabel;
import static com.pte.notification.internal.template.EmailLayout.button;
import static com.pte.notification.internal.template.EmailLayout.callout;
import static com.pte.notification.internal.template.EmailLayout.escape;
import static com.pte.notification.internal.template.EmailLayout.fallbackLink;
import static com.pte.notification.internal.template.EmailLayout.fields;
import static com.pte.notification.internal.template.EmailLayout.heading;
import static com.pte.notification.internal.template.EmailLayout.linkHint;
import static com.pte.notification.internal.template.EmailLayout.page;
import static com.pte.notification.internal.template.EmailLayout.paragraph;
import static com.pte.notification.internal.template.EmailLayout.summary;

/**
 * PTE Prep's card e-mails, in English and short enough to read without scrolling: logo, a few lines, copy-friendly
 * fields or a button, and a footer. Built for mail clients rather than browsers: nested tables, inline styles and a
 * `bgcolor` button that Outlook can draw. The only image is the project logo, attached to the message and referenced as
 * {@code cid:pte-logo} (see {@link #LOGO_CID}); nothing is loaded from the internet. Every value an account controls is
 * HTML-escaped; links come only from our own configuration. Each mail also has a plain-text twin.
 */
public final class BrandedEmailTemplate {

    /** Content-ID of the inline logo; the sender attaches {@code notification/logo-mark.png} under this id. */
    public static final String LOGO_CID = EmailLayout.LOGO_CID;

    private BrandedEmailTemplate() {
    }

    public static RenderedEmail passwordReset(List<Link> links, int expiresInMinutes, int year) {
        String subject = BRAND + " - Reset your password";
        StringBuilder rows = new StringBuilder()
                .append(heading("Reset your password"))
                .append(paragraph(BODY, "Use the button below to choose a new password for your " + BRAND
                        + " account. The link works once and expires in <strong>" + expiresInMinutes
                        + " minutes</strong>."));
        for (Link link : links) {
            rows.append(accountLabel(link.username()))
                    .append(button(link.url(), "Reset password"));
        }
        rows.append(paragraph(MUTED, "Did not ask for this? Ignore this email and your password stays the same."))
                .append(paragraph(MUTED, "Button not working? Copy this link into your browser:"));
        for (Link link : links) {
            rows.append(fallbackLink(links.size() > 1 ? link.username() : null, link.url()));
        }

        StringBuilder text = new StringBuilder(BRAND).append("\n\nReset your password\n")
                .append("Open the link below to choose a new password. It works once and expires in ")
                .append(expiresInMinutes).append(" minutes.\n\n");
        for (Link link : links) {
            text.append("- ").append(link.username()).append(": ").append(link.url()).append('\n');
        }
        text.append("\nDid not ask for this? Ignore this email and your password stays the same.\n");

        return new RenderedEmail(subject, text.toString(), page("Reset your password", rows.toString(), year));
    }

    public static RenderedEmail temporaryCredentials(String fullName, String username, String temporaryPassword,
            int year) {
        return temporaryCredentials(fullName, null, null, username, temporaryPassword, null, true, year);
    }

    /**
     * Credentials card shared by both new-account welcome emails ({@code newAccount = true}) and admin-issued
     * temporary password resets ({@code newAccount = false}). Dynamic title and intro distinguish the two flows while
     * keeping the summary card, sign-in button, fallback link, and amber callout uniform.
     */
    public static RenderedEmail temporaryCredentials(String fullName, String organizationName, String roleLabel,
            String username, String temporaryPassword, String loginUrl, boolean newAccount, int year) {
        boolean named = fullName != null && !fullName.isBlank();
        boolean hasOrg = organizationName != null && !organizationName.isBlank();
        boolean hasRole = roleLabel != null && !roleLabel.isBlank();
        boolean hasLoginUrl = loginUrl != null && !loginUrl.isBlank();

        boolean isStudent = "Student".equalsIgnoreCase(roleLabel);
        String title = newAccount ? "Welcome to " + BRAND : "Your temporary password";
        String subject = "[" + BRAND + "] " + (newAccount ? "Welcome to " + BRAND : "Your temporary password")
                + (hasOrg ? " - " + singleLine(organizationName) : "");
        String greeting = named ? "Hi " + escape(fullName) + "," : "Hi,";
        String plainGreeting = named ? "Hi " + fullName + "," : "Hi,";

        String introHtml;
        String introText;
        if (newAccount) {
            if (isStudent) {
                introHtml = hasOrg
                        ? "Your account for <strong>" + escape(organizationName)
                                + "</strong> is ready. Use the details below to sign in to " + BRAND
                                + " Practice or the exam app."
                        : "Your " + BRAND + " student account is ready. Use the details below to sign in to " + BRAND
                                + " Practice or the exam app.";
                introText = hasOrg
                        ? "Your account for " + organizationName + " is ready. Use the details below to sign in to "
                                + BRAND + " Practice or the exam app."
                        : "Your " + BRAND + " student account is ready. Use the details below to sign in to " + BRAND
                                + " Practice or the exam app.";
            } else {
                introHtml = hasOrg
                        ? "Your account for <strong>" + escape(organizationName)
                                + "</strong> is ready. Use the details below to sign in to " + BRAND + "."
                        : "Your " + BRAND + " account is ready. Use the details below to sign in.";
                introText = hasOrg
                        ? "Your account for " + organizationName + " is ready. Use the details below to sign in to "
                                + BRAND + "."
                        : "Your " + BRAND + " account is ready. Use the details below to sign in.";
            }
        } else {
            introHtml = hasOrg
                    ? "A temporary password was set for your <strong>" + escape(organizationName)
                            + "</strong> account on " + BRAND + ". Use the details below to sign in."
                    : "A temporary password was set for your " + BRAND
                            + " account. Use the details below to sign in.";
            introText = hasOrg
                    ? "A temporary password was set for your " + organizationName + " account on " + BRAND
                            + ". Use the details below to sign in."
                    : "A temporary password was set for your " + BRAND
                            + " account. Use the details below to sign in.";
        }

        String ctaLabel = isStudent ? "Sign in to " + BRAND + " Practice" : "Sign in to " + BRAND;

        java.util.ArrayList<String[]> summaryRows = new java.util.ArrayList<>();
        if (hasOrg) {
            summaryRows.add(new String[] {"Organization", organizationName, "text"});
        }
        if (hasRole) {
            summaryRows.add(new String[] {"Role", roleLabel, "badge-info"});
        }
        summaryRows.add(new String[] {"Username", username, "mono"});
        summaryRows.add(new String[] {"Temporary password", temporaryPassword, "mono"});

        StringBuilder rows = new StringBuilder()
                .append(heading(title))
                .append(paragraph(BODY, greeting))
                .append(paragraph(BODY, introHtml))
                .append(summary(summaryRows.toArray(String[][]::new)));
        if (hasLoginUrl) {
            rows.append(button(loginUrl, ctaLabel))
                    .append(linkHint("Button not working? Copy this link into your browser:", loginUrl));
        }
        rows.append(callout("<strong>Keep this password private.</strong> It is temporary: you will be asked to"
                        + " choose a new one the first time you sign in."))
                .append(paragraph(MUTED, "Did not expect this? Contact your center or administrator."))
                .append(paragraph(BODY, "Warm regards,<br>The " + BRAND + " team"));

        StringBuilder text = new StringBuilder(BRAND).append("\n\n").append(title).append("\n\n")
                .append(plainGreeting).append("\n\n")
                .append(introText).append("\n\n");
        if (hasOrg) {
            text.append("Organization: ").append(organizationName).append('\n');
        }
        if (hasRole) {
            text.append("Role: ").append(roleLabel).append('\n');
        }
        text.append("Username: ").append(username).append('\n')
                .append("Temporary password: ").append(temporaryPassword).append("\n\n");
        if (hasLoginUrl) {
            text.append("Sign in: ").append(loginUrl).append("\n\n");
        }
        text.append("Keep this password private. It is temporary: you will be asked to choose a new one the first")
                .append(" time you sign in.\n\n")
                .append("Did not expect this? Contact your center or administrator.\n\n")
                .append("Warm regards,\nThe ").append(BRAND).append(" team\n");

        return new RenderedEmail(subject, text.toString(), page(title, rows.toString(), year));
    }
}
