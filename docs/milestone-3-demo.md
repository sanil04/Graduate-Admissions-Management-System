# Milestone 3 demo runbook

Show one application from registration to admission, including the PDF, professor assessment and both notification emails. Use synthetic applicant data and a fresh account for each rehearsal because an applicant can submit only one application per cycle.

## Prepare before recording

Use JDK 21 or newer, Docker Desktop and the current reviewed application build. Open a terminal in the repository and check that the application and evaluation deadlines are still open. The seeded Fall 2027 cycle closes applications on January 15, 2027 and evaluations on March 1, 2027.

Start Mailpit locally. On the first run:

```powershell
docker run -d --name mailpit -p 127.0.0.1:1025:1025 -p 127.0.0.1:8025:8025 axllent/mailpit
```

If the container already exists, use `docker start mailpit`. If it is paused from the circuit-breaker demonstration, use `docker unpause mailpit`.

Build and start the application with local SMTP settings:

```powershell
.\mvnw.cmd clean verify
$env:SPRING_MAIL_HOST = "127.0.0.1"
$env:SPRING_MAIL_PORT = "1025"
$env:NOTIFICATIONS_BASE_URL = "http://127.0.0.1:8080"
java -jar target/gradadmissions-0.0.1-SNAPSHOT.jar
```

Keep the terminal open. Use these tabs:

- Application: <http://127.0.0.1:8080/>
- Mailpit inbox: <http://127.0.0.1:8025/>

Prepare three small PDF files for the CV, diploma and grade audit. Clear old messages from the local Mailpit inbox before the rehearsal. Local application data resets when the application stops, and restarting the application resets the email circuit breaker. Mailpit captures the messages locally; this setup does not deliver them to real inboxes.

## Recording sequence

| Step | Action | What to show or say |
|---|---|---|
| 1. Register | From the home page, create an applicant account with a new email and log in | "This applicant starts with their own account. The status page shows that they have not applied yet." |
| 2. Save a draft | Start an application, check the name and account email, choose AI and Alice Chen, then save the draft | "A draft can be saved before submission. The application deadline is shown here." |
| 3. Upload documents | Open Application documents and upload the CV, diploma and grade audit, each under 5 MB | Open one download to show that the uploaded PDF is available. Return to the application. |
| 4. Submit | Submit the completed draft, then open Applicant from the navigation | "The status is Submitted. Documents are now read-only." |
| 5. Filter and route | Log out. Log in as admin. Open submitted applications, filter by AI and Submitted, then open the new applicant. Select Alice Chen and route the application | Show `Emails: 1 sent, 0 failed, 0 skipped.` and the application under review. The CSV export uses the same filters if it is included in the recording. |
| 6. Show the professor email | Switch to Mailpit and open the message to Alice | Point out the applicant, research field, evaluation deadline and professor-page link. |
| 7. Assess | Log out of the application and log in as Alice. Open the assigned application, download a document, choose a recommendation and enter a short assessment | "A professor can open an application assigned to them and submit one assessment before the evaluation deadline." Confirm the assessment. |
| 8. Decide | Log out and log in as admin again. Open the application and show the submitted assessment and recommendation counts. Choose Admit | "The admin makes the final decision. The page records the decision time and whether the applicant was emailed." Show the successful email result. |
| 9. Show the applicant email | Switch to Mailpit and open the new message to the applicant | "The decision email tells the applicant the outcome and links to their status page. Internal assessment comments are not included." |
| 10. Check the status | Log out of the application and log back in as the new applicant | Show Admitted, the document links and the absence of edit/upload controls. |

## Demo accounts

| Role | Email | Password |
|---|---|---|
| Admin | `admin@gradadmissions.local` | `admin123` |
| Alice Chen | `achen@gradadmissions.local` | `prof123` |
| Applicant | The new account created in step 1 | The password chosen during registration |

Use the application's Log out button when changing roles. The sessions and permissions are part of the demonstration.

## Checks before submission

- Run `./mvnw clean verify` and link the green PR checks. PR #90 adds the complete registration-to-decision-email test for #71; confirm it has merged before relying on it as part of the final build.
- Rehearse the sequence against the build that will be recorded. Check the role navigation, document links and the return links on error pages.
- Check `Application.decidedAt`, `Application.decisionNotifiedAt` and `Evaluation.version` against the README diagrams and `docs/schema.sql`. Those fields are already represented in the model, diagrams and SQL.
- For the deployed demonstration, confirm the latest successful main-branch deployment in GitHub Actions and check the SMTP configuration with the project account owner. Use the application's email result and a received message as delivery evidence.
- Each member links their successful deployment runs in #75 so the team can verify the required deployment frequency. The recording and this documentation do not replace that evidence.

Stop the local application with Ctrl+C after recording. Stop the demo inbox with `docker stop mailpit`.
