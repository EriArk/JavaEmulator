# SPDX-License-Identifier: GPL-3.0-only
import os
class Nvm:
    def __init__(self):
        self.path = os.getcwd() + '/.picopad-nvm'
        self.data = bytearray(4096)
        try:
            with open(self.path, 'rb') as image:
                image.readinto(self.data)
        except OSError:
            pass
    def __len__(self):
        return len(self.data)
    def __getitem__(self, key):
        return self.data[key]
    def __setitem__(self, key, value):
        self.data[key] = value
        with open(self.path, 'wb') as image:
            image.write(self.data)
