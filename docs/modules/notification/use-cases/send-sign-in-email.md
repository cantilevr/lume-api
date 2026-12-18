# Send a sign-in email

## What it does

When a sign-in or invite link is asked for, it issues the link and emails it to the person, in their
language, greeting them by name, and naming the account for an invite. A sign-in link asked for from
Console's connect page carries that authorization's id, so it opens the connect page again once
signed in. If the link was cancelled
meanwhile, because a newer one was asked for, it does nothing: the newer link's email is on its way. If
Resend fails, the event is delivered again later, and the retry issues the link again, so it sends a
working one. If Resend sent the email but its answer never arrived, the retry sends a second one, and
only that one's link works (see `domain.md`).

## Who

`notification:sign-in-emails:send`, held by the `SystemActor`. Sent by `SignInLinkListener`, so it's
checked as the system, and logged, where logged, as the actor who caused the event.

## The command

Outside any account: neither claimed nor logged. Its id comes from the event and the listener.

```mermaid
classDiagram
  class SendSignInEmail {
    <<CommandUseCase>>
    +permission SIGN_IN_EMAILS_SEND
    +execute(Command)
  }
  class SendSignInEmail_Command {
    +PersonId person
    +MagicLinkId link
    +LinkPurpose purpose
    +AccountId? account
    +UUID? authorization
  }
  SendSignInEmail ..> SendSignInEmail_Command
  SendSignInEmail --> LinkIssuer
  SendSignInEmail --> Recipients
  SendSignInEmail --> EmailComposer
  SendSignInEmail --> EmailSender
```

## Refusals

None of its own. A failure fails the delivery, which is retried, 1, 2, 4, 8 minutes apart, then hourly,
and reported as an error on the 10th failure.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant Reg as Event registry
  participant L as SignInLinkListener
  participant D as Dispatcher
  participant UC as SendSignInEmail
  participant LI as LinkIssuer
  participant Id as IdentityApi
  participant Rc as Recipients
  participant Acc as AccountApi
  participant Cm as EmailComposer
  participant S as EmailSender
  Reg-)L: SignInLinkRequested, after the commit
  L->>D: send(SendSignInEmail.Command), through Listening
  D->>D: allows SystemActor notification:sign-in-emails:send
  D->>UC: execute(command), not claimed
  UC->>LI: issue(link)
  LI->>Id: issueLink(link), joining a short transaction outside any account
  alt the link was cancelled meanwhile
    Id-->>UC: none, and it stops
  end
  Id-->>UC: IssuedLink, with the token, when it was issued and when it expires
  UC->>Rc: person(id)
  Rc->>Id: person(id)
  opt an invite
    UC->>Rc: accountName(account)
    Rc->>Acc: get(account), in that account's transaction
  end
  UC->>Cm: compose(the kind, the language, name, link, account name, the authorization to return to)
  Cm-->>UC: OutgoingEmail, holding the link and when it was issued, its key derived from them
  UC->>S: send(email), outside any transaction
  alt Resend fails
    S-->>Reg: the delivery fails, and is retried later
  end
```
