/*
 * Cryogenic Launcher
 * Copyright (C) 2026 RussoViller
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 *
 * Additional terms under Section 7 of the License: see RVCLapk1.2.md, Section 3.
 */

#include <filamat/MaterialBuilder.h>
#include <filamat/Package.h>
// o pacote do Filament não traz este cabeçalho: só o que é usado aqui, com espaço de sobra para o objeto
namespace utils { class JobSystem { public: explicit JobSystem(unsigned threads=0,unsigned adoptable=1) noexcept; void adopt(); private: alignas(64) char room[1<<18]; }; }
#include <fstream>
#include <sstream>
#include <cstdio>
#include <unistd.h>
using namespace filamat; using MB=MaterialBuilder;
static std::string rd(const char*p){ std::ifstream f(p); std::stringstream s; s<<f.rdbuf(); return s.str(); }
int main(int c,char**v){ bool desk=c>1; MB::init(); static utils::JobSystem js; js.adopt();
  auto base=[&](MB&b,const char*n){ b.name(n).shading(filament::Shading::UNLIT).platform(desk?MB::Platform::DESKTOP:MB::Platform::MOBILE).targetApi(desk?MB::TargetApi::OPENGL:MB::TargetApi::OPENGL|MB::TargetApi::VULKAN).flipUV(false).optimization(MB::Optimization::PERFORMANCE)
     .variantFilter(uint32_t(filament::UserVariantFilterBit::DIRECTIONAL_LIGHTING)|uint32_t(filament::UserVariantFilterBit::DYNAMIC_LIGHTING)|uint32_t(filament::UserVariantFilterBit::SHADOW_RECEIVER)|uint32_t(filament::UserVariantFilterBit::SKINNING)|uint32_t(filament::UserVariantFilterBit::VSM)|uint32_t(filament::UserVariantFilterBit::FOG)|uint32_t(filament::UserVariantFilterBit::SSR)|uint32_t(filament::UserVariantFilterBit::STE)); };
  std::string d=desk?"desk/":"mobile/";
  auto out=[&](MB&b,std::string n){ Package p=b.build(js); if(!p.isValid()){ printf("ERRO %s\n",n.c_str()); _exit(1);} std::ofstream(d+n,std::ios::binary).write((const char*)p.getData(),p.getSize()); printf("%s %zu\n",(d+n).c_str(),p.getSize()); };
  std::string a=rd("sofa.vs"),b=rd("sofa.fs"),e=rd("snow.vs"),f=rd("snow.fs"),g=rd("button.vs"),h=rd("button.fs"),i=rd("halo.vs"),j=rd("halo.fs");
  { MB m; base(m,"cryo_sofa"); m.require(filament::VertexAttribute::UV0).parameter("baseColorMap",MB::SamplerType::SAMPLER_2D).parameter("front",MB::UniformType::FLOAT,MB::ParameterPrecision::HIGH)
      .variable(MB::Variable::CUSTOM0,"obj",MB::ParameterPrecision::HIGH).blending(filament::BlendingMode::MASKED).maskThreshold(0.5f).alphaToCoverage(true).doubleSided(true).culling(MB::CullingMode::NONE).materialVertex(a.c_str()).material(b.c_str()); out(m,"sofa.filamat"); }
  { MB m; base(m,"cryo_snow"); m.require(filament::VertexAttribute::UV0).require(filament::VertexAttribute::CUSTOM0).require(filament::VertexAttribute::CUSTOM1).parameter("time",MB::UniformType::FLOAT,MB::ParameterPrecision::HIGH)
      .variable(MB::Variable::CUSTOM0,"look").variable(MB::Variable::CUSTOM1,"tint").blending(filament::BlendingMode::TRANSPARENT).depthWrite(false).culling(MB::CullingMode::NONE).materialVertex(e.c_str()).material(f.c_str()); out(m,"snow.filamat"); }
  const auto F1=MB::UniformType::FLOAT, F2=MB::UniformType::FLOAT2, F3=MB::UniformType::FLOAT3, F4=MB::UniformType::FLOAT4; const auto HI=MB::ParameterPrecision::HIGH;
  { MB m; base(m,"cryo_button"); m.require(filament::VertexAttribute::CUSTOM0).parameter("labelA",MB::SamplerType::SAMPLER_2D).parameter("labelB",MB::SamplerType::SAMPLER_2D).parameter("grad",5,F4)
      .parameter("ice",F3).parameter("navy",F3).parameter("ink",F3).parameter("glass",F1).parameter("time",F1,HI).parameter("phase",F1).parameter("touch",F2,HI).parameter("wave",F1,HI).parameter("glow",F1).parameter("busy",F1).parameter("gone",F1).parameter("open",F1,HI).parameter("seed",F1,HI).parameter("heat",F1)
      .variable(MB::Variable::CUSTOM0,"obj",HI).variable(MB::Variable::CUSTOM1,"nrm").variable(MB::Variable::CUSTOM2,"eye",HI).variable(MB::Variable::CUSTOM3,"lit")
      .blending(filament::BlendingMode::TRANSPARENT).depthWrite(true).culling(MB::CullingMode::BACK).materialVertex(g.c_str()).material(h.c_str()); out(m,"button.filamat"); }
  { MB m; base(m,"cryo_halo"); m.parameter("color",F3).parameter("power",F1).parameter("wave",F1).parameter("reach",F1).parameter("open",F1,HI).parameter("seed",F1,HI).parameter("heat",F1).parameter("flake",F1).parameter("flakeTurn",F1,HI).parameter("flakeGlow",F1).parameter("flakeSize",F1)
      .variable(MB::Variable::CUSTOM0,"obj",HI).blending(filament::BlendingMode::TRANSPARENT).depthWrite(false).culling(MB::CullingMode::NONE).materialVertex(i.c_str()).material(j.c_str()); out(m,"halo.filamat"); }
  std::string k=rd("spark.vs"),l=rd("spark.fs");
  { MB m; base(m,"cryo_spark"); m.require(filament::VertexAttribute::UV0).require(filament::VertexAttribute::CUSTOM0).parameter("color",F3)
      .variable(MB::Variable::CUSTOM0,"look").blending(filament::BlendingMode::TRANSPARENT).depthWrite(false).culling(MB::CullingMode::NONE).materialVertex(k.c_str()).material(l.c_str()); out(m,"spark.filamat"); }
  fflush(stdout); _exit(0); }
