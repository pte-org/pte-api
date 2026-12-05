package com.pte.notification.internal.template;

import static com.pte.notification.internal.template.EmailHeaders.singleLine;
import static com.pte.notification.internal.template.EmailLayout.BODY;
import static com.pte.notification.internal.template.EmailLayout.BRAND;
import static com.pte.notification.internal.template.EmailLayout.button;
import static com.pte.notification.internal.template.EmailLayout.dangerCallout;
import static com.pte.notification.internal.template.EmailLayout.callout;
import static com.pte.notification.internal.template.EmailLayout.escape;
import static com.pte.notification.internal.template.EmailLayout.heading;
import static com.pte.notification.internal.template.EmailLayout.linkHint;
import static com.pte.notification.internal.template.EmailLayout.mailtoLink;
import static com.pte.notification.internal.template.EmailLayout.page;
import static com.pte.notification.internal.template.EmailLayout.paragraph;
import static com.pte.notification.internal.template.EmailLayout.steps;
import static com.pte.notification.internal.template.EmailLayout.summary;

/** The organization application e-mails (received, approved, rejected), in the layout of {@link BrandedEmailTemplate}. */
public final class ApplicationEmailTemplate {

    private ApplicationEmailTemplate() {
    }

    /**
     * Approval mail: the Host always gets a new account, so it carries the generated username and password and a
     * button to the sign-in page. {@code supportEmail} may be blank, in which case the contact line is left out.
     */
    public static RenderedEmail applicationApproved(String organizationName, String tenantCode, String username,
            String temporaryPassword, String loginUrl, String supportEmail, int year) {
        String subject = "[" + BRAND + "] Your application was approved - " + singleLine(organizationName);
        boolean hasSupport = supportEmail != null && !supportEmail.isBlank();
        String rows = heading("Your application was approved")
                + paragraph(BODY, "Dear " + escape(organizationName) + " team,")
                + paragraph(BODY, "Congratulations! Your organization is ready on " + BRAND + ". Use the details below"
                        + " to sign in as Host Admin.")
                + summary(new String[][] {{"Organization", organizationName, "text"},
                        {"Tenant code", tenantCode, "mono"}, {"Username", username, "mono"},
                        {"Temporary password", temporaryPassword, "mono"},
                        {"Status", "Approved", "badge-success"}})
                + button(loginUrl, "Sign in to " + BRAND)
                + linkHint("Button not working? Copy this link into your browser:", loginUrl)
                + callout("<strong>Keep this password private.</strong> It is temporary: you will be asked to choose a"
                        + " new one the first time you sign in.")
                + (hasSupport ? paragraph(BODY, "Need help getting started? Write to " + mailtoLink(supportEmail) + ".")
                        : "")
                + paragraph(BODY, "Warm regards,<br>The " + BRAND + " team");

        StringBuilder text = new StringBuilder(BRAND).append("\n\nYour application was approved\n\n")
                .append("Dear ").append(organizationName).append(" team,\n\n")
                .append("Congratulations! Your organization is ready on ").append(BRAND)
                .append(". Use the details below to sign in as Host Admin.\n\n")
                .append("Organization: ").append(organizationName).append('\n')
                .append("Tenant code: ").append(tenantCode).append('\n')
                .append("Username: ").append(username).append('\n')
                .append("Temporary password: ").append(temporaryPassword).append("\n\n")
                .append("Sign in: ").append(loginUrl).append("\n\n")
                .append("Keep this password private. It is temporary: you will be asked to choose a new one the first")
                .append(" time you sign in.\n");
        if (hasSupport) {
            text.append("\nNeed help getting started? Write to ").append(supportEmail).append(".\n");
        }
        text.append("\nWarm regards,\nThe ").append(BRAND).append(" team\n");

        return new RenderedEmail(subject, text.toString(), page("Your application was approved", rows, year));
    }

    /**
     * Confirmation sent when an application is submitted: what we received, what happens next and where to write.
     * {@code supportEmail} may be blank, in which case the contact line is left out.
     */
    public static RenderedEmail applicationReceived(String organizationName, String requestedCode, int responseHours,
            String supportEmail, int year) {
        String subject = "[" + BRAND + "] We've received your application - " + singleLine(organizationName);
        boolean hasSupport = supportEmail != null && !supportEmail.isBlank();
        String rows = heading("Application received")
                + paragraph(BODY, "Dear " + escape(organizationName) + " team,")
                + paragraph(BODY, "Thank you for choosing " + BRAND + ". We have received your onboarding request with"
                        + " the details below.")
                + summary(new String[][] {{"Organization", organizationName, "text"},
                        {"Requested tenant code", requestedCode, "mono"}, {"Status", "Pending review", "badge"}})
                + paragraph(BODY, "<strong>What happens next</strong>")
                + steps(new String[][] {
                        {"Review:", "our team is checking your details and will reply within <strong>"
                                + responseHours + " hours</strong>."},
                        {"Account setup:", "once approved, we will email you the Host Admin sign-in details so you"
                                + " can set up your center."}})
                + (hasSupport ? paragraph(BODY, "Questions, or need to change your application? Write to "
                        + mailtoLink(supportEmail) + ".") : "")
                + paragraph(BODY, "Warm regards,<br>The " + BRAND + " team");

        String text = BRAND + "\n\nApplication received\n\n"
                + "Dear " + organizationName + " team,\n\n"
                + "Thank you for choosing " + BRAND + ". We have received your onboarding request with the details"
                + " below.\n\n"
                + "Organization: " + organizationName + "\n"
                + "Requested tenant code: " + requestedCode + "\n\n"
                + "What happens next\n"
                + "- Review: our team is checking your details and will reply within " + responseHours + " hours.\n"
                + "- Account setup: once approved, we will email you the Host Admin sign-in details so you can set up"
                + " your center.\n"
                + (hasSupport ? "\nQuestions, or need to change your application? Write to " + supportEmail + ".\n" : "")
                + "\nWarm regards,\nThe " + BRAND + " team\n";

        return new RenderedEmail(subject, text, page("Application received", rows, year));
    }

    /**
     * Rejection mail: names the application, gives the reviewer's reason as plain text, and links back to the
     * registration page. {@code supportEmail} may be blank, in which case the contact line is left out.
     */
    public static RenderedEmail applicationRejected(String organizationName, String requestedCode, String reason,
            String registerUrl, String supportEmail, int year) {
        String subject = "[" + BRAND + "] Update on your application - " + singleLine(organizationName);
        boolean hasSupport = supportEmail != null && !supportEmail.isBlank();
        String rows = heading("Update on your application")
                + paragraph(BODY, "Dear " + escape(organizationName) + " team,")
                + paragraph(BODY, "Thank you for your interest in " + BRAND + ". After reviewing your request, we are"
                        + " unable to approve your application at this time.")
                + summary(new String[][] {{"Organization", organizationName, "text"},
                        {"Requested tenant code", requestedCode, "mono"}, {"Status", "Not approved", "badge-danger"}})
                + dangerCallout("<strong>Reason</strong><br>" + escape(reason.replace("\r\n", "\n").replace('\r', '\n')).replace("\n", "<br>"))
                + paragraph(BODY, "You are welcome to address the reason above and submit a new application.")
                + button(registerUrl, "Submit a new application")
                + linkHint("Button not working? Copy this link into your browser:", registerUrl)
                + (hasSupport ? paragraph(BODY, "Think this was a mistake, or need to explain more? Write to "
                        + mailtoLink(supportEmail) + ".") : "")
                + paragraph(BODY, "Warm regards,<br>The " + BRAND + " team");

        StringBuilder text = new StringBuilder(BRAND).append("\n\nUpdate on your application\n\n")
                .append("Dear ").append(organizationName).append(" team,\n\n")
                .append("Thank you for your interest in ").append(BRAND)
                .append(". After reviewing your request, we are unable to approve your application at this time.\n\n")
                .append("Organization: ").append(organizationName).append('\n')
                .append("Requested tenant code: ").append(requestedCode).append('\n')
                .append("Status: Not approved\n\n")
                .append("Reason: ").append(reason).append("\n\n")
                .append("You are welcome to address the reason above and submit a new application: ")
                .append(registerUrl).append('\n');
        if (hasSupport) {
            text.append("\nThink this was a mistake, or need to explain more? Write to ").append(supportEmail)
                    .append(".\n");
        }
        text.append("\nWarm regards,\nThe ").append(BRAND).append(" team\n");

        return new RenderedEmail(subject, text.toString(), page("Update on your application", rows, year));
    }
}
