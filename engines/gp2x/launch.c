// SPDX-License-Identifier: GPL-3.0-only
#include <sys/prctl.h>
#include <signal.h>
#include <unistd.h>
int main(int argc, char **argv) {
    pid_t parent=getppid();
    if (argc < 2 || parent == 1 || prctl(PR_SET_PDEATHSIG,SIGTERM) || getppid()!=parent) return 1;
    execv(argv[1], argv+1);
    return 1;
}
