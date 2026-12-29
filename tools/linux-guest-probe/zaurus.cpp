// SPDX-License-Identifier: GPL-3.0-only
#include "disk.h"

int main(int argc, char **argv) {
    return argc == 3 ? prepareDisk(argv[1], argv[2]) : 2;
}
