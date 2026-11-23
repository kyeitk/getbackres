int rows = int(ceil(float(frames) / float(turn)));
            
            vec2 anisize = vec2(
                onesize.x * float(min(turn, frames)),  
                onesize.y * float(rows)                
            );
            
            vec2 frsize = onesize / textureSize(Sampler0, 0);
            
            int ckframe;
            
            if (randomon) {
                float randomSpeed = speed * 2.0;
                float timeIndex = floor(GameTime * 24000.0 / randomSpeed);
                ckframe = int(random(timeIndex) * float(frames));
            } else if (zfdf) {
                float totalFrames = float(frames * 2 - 2);
                float period = mod(GameTime * 24000.0, speed * totalFrames);
                float frameProgress = period / speed;
                
                if (frameProgress < float(frames)) {
                    ckframe = int(floor(frameProgress));
                } else {
                    float reverseProgress = frameProgress - float(frames);
                    ckframe = frames - 2 - int(floor(reverseProgress));
                }
            } else {
                float period = mod(GameTime * 24000.0, speed * float(frames));
                ckframe = int(floor(period / speed));
            }
            
            ckframe = clamp(ckframe, 0, frames - 1);
            
            int hengl = ckframe % turn;   
            int shul = ckframe / turn;    
            
            vec2 fraoffset = vec2(
                float(hengl) * frsize.x, 
                float(shul) * frsize.y
            );
            
            texCoord0 = vec2(
                corner.x * frsize.x,
                corner.y * frsize.y
            ) + fraoffset + anivertex;
            
            if (ckframe >= frames) {
                texCoord0 = vec2(0.0);  
            }
