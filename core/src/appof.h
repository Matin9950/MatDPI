/*
 * Identifying the program that opened a connection. On desktop systems
 * the engine consults the operating system's socket/process table. On phones
 * the VPN tunnel supplies a compact note containing protocol, address family,
 * ports and endpoint addresses; appof_set_lookup resolves the owning app.
 *
 * The identity is used by APPS reporting and by connection attribution. The
 * tunnel note is not an authorization mechanism: it identifies the socket
 * owner, while routing policy is handled independently.
 */
#ifndef SHROUDLY_APPOF_H
#define SHROUDLY_APPOF_H

#include <stddef.h>
#include <stdint.h>

#define APP_NOTE_0   0x06
#define APP_NOTE_1   0x53   /* 'S' */
#define APP_NOTE_LEN 40     /* with the two above */
#define APPOF_KEY    200
#define APPOF_MAX    64

typedef struct {
  uint8_t  set;     /* 0: not known */
  uint8_t  proto;   /* 6, 17 */
  uint8_t  fam;     /* 4, 6 */
  uint16_t sport, dport;
  uint8_t  src[16], dst[16];
} app_flow;

/* The note after its first two bytes (APP_NOTE_LEN - 2 of them): 0, or -1
 * when it is not one. */
int  appof_note(const uint8_t *b, app_flow *f);
/* The whole note for f into b (APP_NOTE_LEN bytes): its length, or 0 when
 * there is nothing to say. */
int  appof_note_put(uint8_t *b, const app_flow *f);

/* The programs picked. add: 1 new, 0 there already, -1 not a key or no room;
 * del: 1 it was there. */

/* Which of n connections (f) are the program key's: mine[i] 1 or 0. */
void appof_whose(const app_flow *f, int n, const char *key, uint8_t *mine);
/* The list (APPS): n open connections, app[i] what appof_seen gave for one
 * before (0: not looked at yet, -1: nobody's), written back. */
void appof_emit(const app_flow *f, int *app, int n);

/* A phone's own way to the owner: writes the key, 0; or -1. */
typedef int (*appof_lookup)(const app_flow *f, char *key, size_t cap);
void appof_set_lookup(appof_lookup fn);
void appof_self(long pid);
/* A new run: nothing picked, nothing seen. */
void appof_forget(void);

#endif
