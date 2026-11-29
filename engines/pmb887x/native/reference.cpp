// SPDX-License-Identifier: GPL-3.0-only
#include "otp.h"
#include <iostream>
#include <string>

int main() {
    std::string name, value, otp0, otp1;
    while (std::cin >> name >> value) {
        if (name == "ESN") otp0 = SiemensFW::esnToOtp(value);
        if (name == "IMEI") otp1 = SiemensFW::imeiToOtp(value);
    }
    if (otp0.empty() || otp1.empty()) return 1;
    std::cout << "otp0=" << otp0 << "\notp1=" << otp1 << '\n';
}
