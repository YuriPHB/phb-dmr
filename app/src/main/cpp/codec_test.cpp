// SPDX-License-Identifier: GPL-3.0-only
#include "mbevocoder.h"
#include <cmath>
#include <cstdio>
#include <cstring>
int main() {
    MBEVocoder tx, rx;
    int16_t in[160], out[160]; uint8_t frame[9], last[9]={};
    long long energy=0; int different=0;
    for(int f=0;f<100;f++) {
        for(int i=0;i<160;i++) {
            double t=(f*160+i)/8000.0;
            in[i]=(int16_t)(5500*sin(6.2831853*180*t)+2500*sin(6.2831853*360*t)+1000*sin(6.2831853*720*t));
        }
        memset(frame,0,sizeof(frame));memset(out,0,sizeof(out));
        tx.encode_2450x1150(in,frame);
        if(memcmp(frame,last,9)) different++;
        memcpy(last,frame,9);
        rx.decode_2450x1150(out,frame);
        for(int i=0;i<160;i++)energy+=(long long)out[i]*out[i];
    }
    printf("AMBE+2: 100 x 160 PCM -> 9 bytes -> 160 PCM; energy=%lld; changed=%d\n",energy,different);
    return energy>1000000 && different>10 ? 0 : 1;
}
