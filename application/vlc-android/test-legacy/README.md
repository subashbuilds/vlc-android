# Legacy unit tests

These tests were written against the test helpers and medialibrary APIs this module used to have.
They no longer compile: their shared helpers were moved to the app module, and several APIs they
mock have since changed or been removed.

They are kept here so they can be ported rather than rewritten. The build does not include this
directory; the unit tests in `test/` (subtitle overlay, playback/media and the remaining util and
browser tests) are the ones CI runs.
