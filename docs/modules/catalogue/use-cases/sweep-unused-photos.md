# Sweep unused photos

## What it does

Deletes an account's photo files that no item points to any more: replaced, removed, left by a
removed wine, or copied by a change that then failed. Only files written a day or more ago are
deleted.

## Who

`catalogue:photos:sweep`, held only by the `SystemActor`. Sent by `UnusedPhotoSweep`, a daily job, once
per open account. `catalogue` is a base module, so it runs whatever products the account has on.

## The command

`SweepUnusedPhotos.Command : Command<Unit>, ForAccount`, so each account's sweep is claimed. It writes
no rows.

```mermaid
classDiagram
  class SweepUnusedPhotos {
    <<CommandUseCase>>
    +permission PHOTOS_SWEEP
    +execute(Command) Unit
  }
  SweepUnusedPhotos --> ItemReader : photosInUse
  SweepUnusedPhotos --> FileIntake : unused, delete
```

## Refusals

None of its own.

## The flow

As sweeping unused logos (see `account/use-cases/sweep-unused-logos.md`): `ItemReader.photosInUse`
answers every item's photo, and `FileIntake.unused(account, catalogue, those)` the rest a day old or
more, which it deletes.
