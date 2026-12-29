// SPDX-License-Identifier: GPL-3.0-only
#include "handset.h"

namespace gph {
// GCC 3.3 GLIBCPP_3.2 on the EZX has a basic_file subobject at offset
// 104 in basic_filebuf. Store a virtual descriptor in that subobject.
// The stream objects, flags and bytes stay with the interpreter checkpoint.
bool streamCall(Guest &g, Name name, const U *a, U &out) {
    constexpr U File=104, Text=Handset+7168;
    if (g.model!=Ezx) return false;
    if (name=="_ZNSt8ios_baseC2Ev" || name=="_ZNSt8ios_baseD2Ev" ||
        name=="_ZNSt9basic_iosIcSt11char_traitsIcEE4initEPSt15basic_streambufIcS1_E" ||
        name=="_ZNSt9basic_iosIcSt11char_traitsIcEE5clearESt12_Ios_Iostate" ||
        name=="_ZNSt6localeD1Ev" || name=="_ZNSt12__basic_fileIcED1Ev") {
        out=a[0];
    } else if (name=="_ZNSt13basic_filebufIcSt11char_traitsIcEEC1Ev") {
        g.write(a[0]+File,0);
        out=a[0];
    } else if (name=="_ZNSt13basic_filebufIcSt11char_traitsIcEE4openEPKcSt13_Ios_Openmode") {
        U fd=g.openFile(g.stringAt(a[1]),(a[2]&16) ? 1|64|512 : 0);
        if (fd<64) { g.write(a[0]+File,fd); out=a[0]; }
    } else if (name=="_ZNKSt12__basic_fileIcE7is_openEv") {
        U fd=g.read(a[0]);
        out=fd>=3 && fd<64 && g.s.files[fd].index;
    } else if (name=="_ZNSt13basic_filebufIcSt11char_traitsIcEE5closeEv") {
        U fd=g.read(a[0]+File);
        if (fd>=3 && fd<64) {
            g.s.files[fd]={};
            g.write(a[0]+File,0);
            out=a[0];
        }
    } else if (name=="_ZNSirsERi") {
        U fd=g.read(a[0]+8+File);
        U count=g.transfer(fd,Text,31,false);
        if (count>0 && count<=31) {
            g.write(Text+count,0,1);
            U args[]={Text,0,10};
            g.write(a[1],g.library("strtol",args));
        }
        out=a[0];
    } else if (name=="_ZNSolsEl" || name=="_ZNSolsEm" || name=="_ZNSolsEPFRSoS_E") {
        std::string field=name=="_ZNSolsEl" ? std::to_string(int32_t(a[1])) :
            name=="_ZNSolsEm" ? std::to_string(a[1]) : "\n";
        U fd=g.read(a[0]+4+File);
        g.copyString(Text,field,32);
        g.transfer(fd,Text,field.size(),true);
        out=a[0];
    } else return false;
    return true;
}
}
